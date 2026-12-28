import { importPKCS8, SignJWT } from 'jose';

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

export async function getPushNotificationsEnabled(pool, userId) {
  const result = await pool.query('SELECT push_notifications_enabled AS enabled FROM users WHERE id=$1 AND deleted_at IS NULL', [userId]);
  return result.rowCount ? { enabled: result.rows[0].enabled !== false } : { error: 'USER_NOT_FOUND' };
}

export async function setPushNotificationsEnabled(pool, userId, enabled) {
  if (typeof enabled !== 'boolean') return { error: 'INVALID_NOTIFY_PREFERENCE' };
  const result = await pool.query(
    'UPDATE users SET push_notifications_enabled=$2 WHERE id=$1 AND deleted_at IS NULL RETURNING push_notifications_enabled AS enabled',
    [userId, enabled],
  );
  return result.rowCount ? { enabled: result.rows[0].enabled } : { error: 'USER_NOT_FOUND' };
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
       JOIN users push_owner ON push_owner.id = pt.user_id AND push_owner.push_notifications_enabled = TRUE AND push_owner.deleted_at IS NULL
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

let cachedFcmCredential = null;

/** Resolve a fresh OAuth access token from a service account, caching until shortly before expiry. */
export async function getFcmAccessToken() {
  const email = process.env.FCM_CLIENT_EMAIL;
  const privateKey = process.env.FCM_PRIVATE_KEY?.replace(/\\n/g, '\n');
  if (!email || !privateKey) return process.env.FCM_ACCESS_TOKEN || null;
  if (cachedFcmCredential?.email === email && cachedFcmCredential.expiresAt > Date.now() + 30_000) {
    return cachedFcmCredential.token;
  }
  const key = await importPKCS8(privateKey, 'RS256');
  const assertion = await new SignJWT({ scope: 'https://www.googleapis.com/auth/firebase.messaging' })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT' })
    .setIssuer(email)
    .setSubject(email)
    .setAudience('https://oauth2.googleapis.com/token')
    .setIssuedAt()
    .setExpirationTime('1h')
    .sign(key);
  const response = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST', signal: AbortSignal.timeout(10_000),
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion
    })
  });
  if (!response.ok) throw new Error('FCM_OAUTH_TOKEN_REQUEST_FAILED');
  const payload = await response.json();
  if (typeof payload.access_token !== 'string' || !Number.isFinite(payload.expires_in)) {
    throw new Error('FCM_OAUTH_TOKEN_RESPONSE_INVALID');
  }
  cachedFcmCredential = {
    email,
    token: payload.access_token,
    expiresAt: Date.now() + Math.max(0, Number(payload.expires_in) * 1000 - 60_000)
  };
  return cachedFcmCredential.token;
}

/** Sends an FCM push via the FCM HTTP v1 API when configured; never throws. */
export async function sendFcmPush(accessToken, tokens, title, body, deepLink) {
  const projectId = process.env.FCM_PROJECT_ID;
  if (!projectId || !Array.isArray(tokens) || tokens.length === 0) return 0;
  let bearer;
  try { bearer = await getFcmAccessToken() || accessToken; } catch { return 0; }
  if (!bearer) return 0;
  let sent = 0;
  const unique = [...new Set(tokens)];
  const iterator = unique.values();
  async function worker() {
    for (const token of iterator) {
    try {
      const response = await fetch('https://fcm.googleapis.com/v1/projects/' + encodeURIComponent(projectId) + '/messages:send', {
        method: 'POST', signal: AbortSignal.timeout(10_000),
        headers: { Authorization: 'Bearer ' + bearer, 'Content-Type': 'application/json' },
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
      await response.body?.cancel();
    } catch { /* push is best-effort; delivery failures never break publishing */ }
    }
  }
  await Promise.all(Array.from({ length: Math.min(4, unique.length) }, worker));
  return sent;
}
