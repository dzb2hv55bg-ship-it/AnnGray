const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const isUuid = (value) => typeof value === 'string' && UUID_PATTERN.test(value);

const FCM_KEY_PATTERN = /^[A-Za-z0-9:_\\-]{64,512}$/;

export function validatePushToken(body) {
  if (!body || typeof body !== 'object') return { error: 'INVALID_BODY' };
  const deviceId = typeof body.device_id === 'string' ? body.device_id.trim().slice(0, 128) : '';
  const fcmToken = typeof body.fcm_token === 'string' ? body.fcm_token.trim() : '';
  if (!deviceId) return { error: 'INVALID_DEVICE_ID' };
  if (!FCM_KEY_PATTERN.test(fcmToken)) return { error: 'INVALID_FCM_TOKEN' };
  return { deviceId, fcmToken };
}

export async function upsertPushToken(pool, userId, deviceId, fcmToken) {
  await pool.query(
    `INSERT INTO push_tokens (user_id, device_id, fcm_token)
     VALUES ($1, $2, $3)
     ON CONFLICT (user_id, device_id) DO UPDATE SET fcm_token = EXCLUDED.fcm_token, updated_at = now()`,
    [userId, deviceId, fcmToken]
  );
}

export async function deletePushToken(pool, userId, deviceId) {
  await pool.query('DELETE FROM push_tokens WHERE user_id = $1 AND device_id = $2', [userId, deviceId]);
}

/**
 * Tokens for room followers and followers of the room owner.
 * Respect each subscription's notify switch, exclude the publishing author,
 * and never deliver across a block relationship with the room owner.
 */
export async function roomSubscriberTokens(pool, spaceId, authorId = null) {
  if (!isUuid(spaceId) || (authorId !== null && !isUuid(authorId))) return [];
  const { rows } = await pool.query(
    `SELECT DISTINCT pt.fcm_token
       FROM push_tokens pt
       JOIN (
         SELECT rs.user_id
           FROM room_subscriptions rs
          WHERE rs.space_id = $1 AND rs.notify = TRUE
         UNION
         SELECT aus.user_id
           FROM author_subscriptions aus
           JOIN spaces followed_room ON followed_room.owner_id = aus.author_id
          WHERE followed_room.id = $1 AND aus.notify = TRUE
       ) subscribers ON subscribers.user_id = pt.user_id
       JOIN spaces room ON room.id = $1
      WHERE room.visibility = 'PUBLIC' AND room.published_at IS NOT NULL AND room.archived_at IS NULL
        AND ($2::uuid IS NULL OR pt.user_id <> $2::uuid)
        AND ($2::uuid IS NULL OR NOT EXISTS (
          SELECT 1 FROM user_blocks publisher_block
           WHERE (publisher_block.blocker_id = pt.user_id AND publisher_block.blocked_id = $2::uuid)
              OR (publisher_block.blocker_id = $2::uuid AND publisher_block.blocked_id = pt.user_id)
        ))
        AND NOT EXISTS (
          SELECT 1 FROM user_blocks b
           WHERE (b.blocker_id = pt.user_id AND b.blocked_id = room.owner_id)
              OR (b.blocker_id = room.owner_id AND b.blocked_id = pt.user_id)
        )`,
    [spaceId, authorId]
  );
  return rows.map((row) => row.fcm_token).filter((token) => typeof token === 'string' && token.length > 0);
}

/** Sends an FCM push via the FCM HTTP v1 API when configured; never throws. */
export async function sendFcmPush(accessToken, tokens, title, body, deepLink) {
  const projectId = process.env.FCM_PROJECT_ID;
  if (!accessToken || !projectId || !Array.isArray(tokens) || tokens.length === 0) return 0;
  let sent = 0;
  for (const token of tokens) {
    try {
      const response = await fetch('https://fcm.googleapis.com/v1/projects/' + encodeURIComponent(projectId) + '/messages:send', {
        method: 'POST',
        headers: { Authorization: 'Bearer ' + accessToken, 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: {
            token,
            notification: { title, body },
            data: deepLink ? { deep_link: deepLink } : undefined,
            android: { priority: 'HIGH', notification: { click_action: 'ru.momento.app.OPEN_ROOM' } }
          }
        })
      });
      if (response.ok) sent += 1;
    } catch { /* push is best-effort; delivery failures never break publishing */ }
  }
  return sent;
}
