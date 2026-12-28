import { randomUUID } from 'node:crypto';
import { hasSpacePermission } from './space-permissions.js';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const MESSAGE_LIMIT = 500;
const PAGE_LIMIT = 100;

export function validateRoomChatBody(value) {
  if (typeof value !== 'string') return { error: 'INVALID_MESSAGE' };
  const body = value.trim();
  if (body.length < 1 || body.length > MESSAGE_LIMIT) return { error: 'INVALID_MESSAGE' };
  return { value: body };
}

async function memberRoom(db, userId, spaceId, lock = false) {
  if (!UUID.test(spaceId) || !UUID.test(userId)) return null;
  const result = await db.query(
    `SELECT s.id,s.owner_id
       FROM spaces s
       JOIN space_members sm ON sm.space_id=s.id AND sm.user_id=$2
      WHERE s.id=$1 AND s.archived_at IS NULL AND s.completed_at IS NULL
        AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
           WHERE (b.blocker_id=$2 AND b.blocked_id=s.owner_id)
              OR (b.blocker_id=s.owner_id AND b.blocked_id=$2)
        )
      ${lock ? 'FOR UPDATE OF s,sm' : ''}`,
    [spaceId,userId],
  );
  return result.rows[0] ?? null;
}

export async function listRoomChatMessages(pool, userId, spaceId, limit = 100, before = null) {
  if (!Number.isInteger(limit) || limit < 1 || limit > PAGE_LIMIT) return { error: 'INVALID_LIMIT' };
  const room = await memberRoom(pool,userId,spaceId);
  if (!room || !await hasSpacePermission(pool,userId,spaceId,'timeline.read')) return { error: 'FORBIDDEN' };
  if (before !== null && (typeof before !== 'string' || !UUID.test(before))) return { error: 'INVALID_CURSOR' };
  const result = await pool.query(
    `SELECT m.id,m.space_id,m.author_id,u.display_name,m.body,m.created_at
       FROM room_chat_messages m
       JOIN users u ON u.id=m.author_id AND u.deleted_at IS NULL
      WHERE m.space_id=$1 AND m.deleted_at IS NULL
        AND ($3::uuid IS NULL OR EXISTS (
          SELECT 1 FROM room_chat_messages cursor
           WHERE cursor.id=$3 AND cursor.space_id=$1
             AND (m.created_at,m.id) < (cursor.created_at,cursor.id)
        ))
        AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
           WHERE (b.blocker_id=$2 AND b.blocked_id=m.author_id)
              OR (b.blocker_id=m.author_id AND b.blocked_id=$2)
        )
      ORDER BY m.created_at DESC,m.id DESC
      LIMIT $4`,
    [spaceId,userId,before,limit],
  );
  return { items: result.rows.reverse() };
}

export async function sendRoomChatMessage(pool, userId, spaceId, bodyInput) {
  const validated = validateRoomChatBody(bodyInput);
  if (validated.error) return validated;
  if (!UUID.test(spaceId) || !UUID.test(userId)) return { error: 'FORBIDDEN' };
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const room = await memberRoom(client,userId,spaceId,true);
    if (!room || !await hasSpacePermission(client,userId,spaceId,'comments.create')) {
      await client.query('ROLLBACK');
      return { error: 'FORBIDDEN' };
    }
    const rate = await client.query(
      `SELECT count(*)::int AS count FROM room_chat_messages
        WHERE space_id=$1 AND author_id=$2 AND created_at > now()-interval '1 minute'`,
      [spaceId,userId],
    );
    if (rate.rows[0]?.count >= 30) {
      await client.query('ROLLBACK');
      return { error: 'RATE_LIMITED' };
    }
    const id = randomUUID();
    const inserted = await client.query(
      `INSERT INTO room_chat_messages(id,space_id,author_id,body)
       VALUES($1,$2,$3,$4)
       RETURNING id,space_id,author_id,body,created_at`,
      [id,spaceId,userId,validated.value],
    );
    const author = await client.query('SELECT display_name FROM users WHERE id=$1 AND deleted_at IS NULL',[userId]);
    await client.query('COMMIT');
    return { message: { ...inserted.rows[0], display_name: author.rows[0]?.display_name ?? 'Участник' } };
  } catch (error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {
    client.release();
  }
}

export async function deleteRoomChatMessage(pool, userId, messageId) {
  if (!UUID.test(messageId) || !UUID.test(userId)) return { error: 'MESSAGE_NOT_FOUND' };
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const found = await client.query(
      `SELECT m.id,m.space_id,m.author_id,s.owner_id
         FROM room_chat_messages m
         JOIN spaces s ON s.id=m.space_id AND s.archived_at IS NULL
         JOIN space_members sm ON sm.space_id=m.space_id AND sm.user_id=$2
        WHERE m.id=$1 AND m.deleted_at IS NULL
        FOR UPDATE OF m,sm`,
      [messageId,userId],
    );
    if (!found.rowCount) {
      await client.query('ROLLBACK');
      return { error: 'MESSAGE_NOT_FOUND' };
    }
    const row = found.rows[0];
    if (row.author_id !== userId && row.owner_id !== userId) {
      await client.query('ROLLBACK');
      return { error: 'FORBIDDEN' };
    }
    await client.query('UPDATE room_chat_messages SET deleted_at=now() WHERE id=$1',[messageId]);
    await client.query('COMMIT');
    return { deleted: true, messageId };
  } catch (error) {
    await client.query('ROLLBACK');
    throw error;
  } finally {
    client.release();
  }
}
