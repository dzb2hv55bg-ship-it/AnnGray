import { isUuid } from './security.js';

const FCM_KEY_PATTERN = /^[A-Za-z0-9:_\-]{64,512}$/;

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

/** Tokens of every user subscribed to a room (room follows + author follows of the room owner). */
export async function roomSubscriberTokens(pool, spaceId) {
  const { rows } = await pool.query(
    `SELECT DISTINCT pt.fcm_token
     FROM push_tokens pt
     JOIN room_subscriptions rs ON rs.user_id = pt.user_id
     WHERE rs.space_id = $1`,
    [spaceId]
  );
  return rows.map((r) => r.fcm_token);
}

/** Sends an FCM push via the FCM HTTP v1 API when configured; never throws. */
export async function sendFcmPush(accessToken, tokens, title, body, deepLink) {
  if (!accessToken || tokens.length === 0) return 0;
  let sent = 0;
  for (const token of tokens) {
    try {
      const response = await fetch('https://fcm.googleapis.com/v1/projects/' + process.env.FCM_PROJECT_ID + '/messages:send', {
        method: 'POST',
        headers: { Authorization: 'Bearer ' + accessToken, 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: {
            token,
            notification: { title, body },
            data: deepLink ? { deep_link: deepLink } : undefined,
            android: { priority: 'HIGH' }
          }
        })
      });
      if (response.ok) sent += 1;
    } catch { /* push is best-effort; delivery failures never break publishing */ }
  }
  return sent;
}
