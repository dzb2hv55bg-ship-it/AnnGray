/** Direct friend graph, separate from public creator subscriptions. */
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const validUuid = (value) => typeof value === 'string' && UUID.test(value);
const orderedPair = (a, b) => [a, b].sort();

export async function searchPeople(pool, userId, query = '', limit = 30) {
  const normalized = String(query ?? '').trim();
  if (normalized.length > 120) return { error: 'INVALID_QUERY' };
  const result = await pool.query(
    `SELECT u.id, u.display_name,
       CASE
         WHEN f.user_low IS NOT NULL THEN 'FRIENDS'
         WHEN sent.id IS NOT NULL THEN 'REQUEST_SENT'
         WHEN incoming.id IS NOT NULL THEN 'REQUEST_RECEIVED'
         ELSE 'NONE'
       END AS relationship,
       COALESCE(sent.id, incoming.id) AS request_id
     FROM users u
     LEFT JOIN friendships f
       ON f.user_low = LEAST($1::uuid, u.id) AND f.user_high = GREATEST($1::uuid, u.id)
     LEFT JOIN LATERAL (
       SELECT id FROM friend_requests
        WHERE sender_id = $1 AND recipient_id = u.id AND status = 'PENDING'
        LIMIT 1
     ) sent ON TRUE
     LEFT JOIN LATERAL (
       SELECT id FROM friend_requests
        WHERE sender_id = u.id AND recipient_id = $1 AND status = 'PENDING'
        LIMIT 1
     ) incoming ON TRUE
     WHERE u.id <> $1 AND u.deleted_at IS NULL
       AND ($2 = '' OR u.display_name ILIKE '%' || $2 || '%')
       AND NOT EXISTS (
         SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = $1 AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = $1)
       )
     ORDER BY LOWER(u.display_name), u.id
     LIMIT $3`,
    [userId, normalized, limit]
  );
  return { items: result.rows };
}

export async function listFriendGraph(pool, userId) {
  const friends = await pool.query(
    `SELECT u.id, u.display_name, f.created_at AS friends_since
       FROM friendships f
       JOIN users u ON u.id = CASE WHEN f.user_low = $1 THEN f.user_high ELSE f.user_low END
      WHERE (f.user_low = $1 OR f.user_high = $1) AND u.deleted_at IS NULL
        AND NOT EXISTS (SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = $1 AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = $1))
      ORDER BY f.created_at DESC LIMIT 200`,
    [userId]
  );
  const incoming = await pool.query(
    `SELECT fr.id, fr.sender_id AS user_id, u.display_name, fr.created_at
       FROM friend_requests fr JOIN users u ON u.id = fr.sender_id
      WHERE fr.recipient_id = $1 AND fr.status = 'PENDING' AND u.deleted_at IS NULL
        AND NOT EXISTS (SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = $1 AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = $1))
      ORDER BY fr.created_at DESC LIMIT 100`,
    [userId]
  );
  const outgoing = await pool.query(
    `SELECT fr.id, fr.recipient_id AS user_id, u.display_name, fr.created_at
       FROM friend_requests fr JOIN users u ON u.id = fr.recipient_id
      WHERE fr.sender_id = $1 AND fr.status = 'PENDING' AND u.deleted_at IS NULL
        AND NOT EXISTS (SELECT 1 FROM user_blocks b
          WHERE (b.blocker_id = $1 AND b.blocked_id = u.id)
             OR (b.blocker_id = u.id AND b.blocked_id = $1))
      ORDER BY fr.created_at DESC LIMIT 100`,
    [userId]
  );
  return { friends: friends.rows, incoming: incoming.rows, outgoing: outgoing.rows };
}

export async function sendFriendRequest(pool, senderId, recipientId) {
  if (!validUuid(recipientId) || senderId === recipientId) return { error: 'INVALID_RECIPIENT' };
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const [low, high] = orderedPair(senderId, recipientId);
    await client.query('SELECT pg_advisory_xact_lock(hashtextextended($1, 0))', [low + ':' + high]);
    const recipient = await client.query('SELECT id FROM users WHERE id=$1 AND deleted_at IS NULL', [recipientId]);
    if (!recipient.rowCount) { await client.query('ROLLBACK'); return { error: 'USER_UNAVAILABLE' }; }
    const blocked = await client.query(
      `SELECT 1 FROM user_blocks WHERE
        (blocker_id=$1 AND blocked_id=$2) OR (blocker_id=$2 AND blocked_id=$1) LIMIT 1`,
      [senderId, recipientId]
    );
    if (blocked.rowCount) { await client.query('ROLLBACK'); return { error: 'USER_UNAVAILABLE' }; }
    const friendship = await client.query(
      'SELECT 1 FROM friendships WHERE user_low=$1 AND user_high=$2',
      [low, high]
    );
    if (friendship.rowCount) { await client.query('ROLLBACK'); return { error: 'ALREADY_FRIENDS' }; }
    const pending = await client.query(
      `SELECT id, sender_id FROM friend_requests
        WHERE status='PENDING' AND ((sender_id=$1 AND recipient_id=$2) OR (sender_id=$2 AND recipient_id=$1))
        LIMIT 1 FOR UPDATE`,
      [senderId, recipientId]
    );
    if (pending.rowCount) {
      await client.query('COMMIT');
      return { requestId: pending.rows[0].id, status: pending.rows[0].sender_id === senderId ? 'PENDING' : 'INCOMING_EXISTS' };
    }
    const created = await client.query(
      `INSERT INTO friend_requests(sender_id,recipient_id) VALUES($1,$2) RETURNING id`,
      [senderId, recipientId]
    );
    await client.query('COMMIT');
    return { requestId: created.rows[0].id, status: 'PENDING' };
  } catch (error) {
    await client.query('ROLLBACK');
    if (error.code === '23505') return { error: 'REQUEST_ALREADY_PENDING' };
    throw error;
  } finally { client.release(); }
}

export async function respondFriendRequest(pool, userId, requestId, action) {
  if (!validUuid(requestId) || !['ACCEPT', 'DECLINE'].includes(action)) return { error: 'INVALID_REQUEST' };
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const found = await client.query(
      'SELECT id,sender_id,recipient_id,status FROM friend_requests WHERE id=$1 FOR UPDATE',
      [requestId]
    );
    if (!found.rowCount || found.rows[0].recipient_id !== userId || found.rows[0].status !== 'PENDING') {
      await client.query('ROLLBACK');
      return { error: 'REQUEST_UNAVAILABLE' };
    }
    const request = found.rows[0];
    const [low, high] = orderedPair(request.sender_id, request.recipient_id);
    const blocked = await client.query(
      `SELECT 1 FROM user_blocks WHERE
        (blocker_id=$1 AND blocked_id=$2) OR (blocker_id=$2 AND blocked_id=$1) LIMIT 1`,
      [request.sender_id, request.recipient_id]
    );
    if (blocked.rowCount) {
      await client.query('UPDATE friend_requests SET status=$2,updated_at=now(),responded_at=now() WHERE id=$1', [requestId, 'CANCELLED']);
      await client.query('COMMIT');
      return { error: 'USER_UNAVAILABLE' };
    }
    if (action === 'ACCEPT') {
      await client.query(
        'INSERT INTO friendships(user_low,user_high) VALUES($1,$2) ON CONFLICT DO NOTHING',
        [low, high]
      );
    }
    await client.query(
      'UPDATE friend_requests SET status=$2,updated_at=now(),responded_at=now() WHERE id=$1',
      [requestId, action === 'ACCEPT' ? 'ACCEPTED' : 'DECLINED']
    );
    await client.query('COMMIT');
    return { status: action === 'ACCEPT' ? 'FRIENDS' : 'DECLINED' };
  } catch (error) {
    await client.query('ROLLBACK');
    throw error;
  } finally { client.release(); }
}

export async function cancelFriendRequest(pool, userId, requestId) {
  if (!validUuid(requestId)) return { error: 'INVALID_REQUEST' };
  const result = await pool.query(
    `UPDATE friend_requests SET status='CANCELLED',updated_at=now(),responded_at=now()
      WHERE id=$1 AND sender_id=$2 AND status='PENDING' RETURNING id`,
    [requestId, userId]
  );
  return result.rowCount ? { cancelled: true } : { error: 'REQUEST_UNAVAILABLE' };
}
