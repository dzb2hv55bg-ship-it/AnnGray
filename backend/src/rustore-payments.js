import { createHash, createPrivateKey, sign as cryptoSign } from 'node:crypto';

const API_BASE = 'https://public-api-m.rustore.ru';
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

function config(env = process.env) {
  const products = new Map([
    [env.RUSTORE_PRODUCT_PLUS_ID, 'PLUS'],
    [env.RUSTORE_PRODUCT_PRO_ID, 'PRO'],
    [env.RUSTORE_PRODUCT_PRO_MAX_ID, 'PRO_MAX'],
  ].filter(([id]) => typeof id === 'string' && id.trim()));
  return {
    keyId: env.RUSTORE_API_KEY_ID,
    privateKey: env.RUSTORE_API_PRIVATE_KEY?.replace(/\\n/g, '\n'),
    packageName: env.RUSTORE_PACKAGE_NAME || 'ru.momento.app',
    products,
    sandbox: env.RUSTORE_USE_SANDBOX === 'true',
  };
}

export function mapRustoreProduct(productId, env = process.env) {
  return config(env).products.get(productId) ?? null;
}

function createAuthPayload(settings, now = new Date()) {
  if (!settings.keyId || !settings.privateKey) throw new Error('RUSTORE_API_NOT_CONFIGURED');
  const timestamp = now.toISOString();
  const key = createPrivateKey(settings.privateKey);
  const signature = cryptoSign('RSA-SHA512', Buffer.from(settings.keyId + timestamp), key).toString('base64');
  return { keyId: settings.keyId, timestamp, signature };
}

export function createRustoreApi({ env = process.env, fetchImpl = globalThis.fetch, now = () => new Date() } = {}) {
  const settings = config(env);
  let tokenCache = null;

  async function getPublicToken() {
    if (tokenCache && tokenCache.expiresAt > Date.now() + 30_000) return tokenCache.value;
    const response = await fetchImpl(`${API_BASE}/public/auth/`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify(createAuthPayload(settings, now())),
      signal: AbortSignal.timeout(10_000),
    });
    if (!response.ok) throw new Error('RUSTORE_AUTH_HTTP_ERROR');
    const payload = await response.json();
    if (payload.code !== 'OK' || !payload.body?.jwe) throw new Error('RUSTORE_AUTH_REJECTED');
    const ttl = Number(payload.body.ttl);
    tokenCache = { value: payload.body.jwe, expiresAt: Date.now() + Math.max(60, Math.min(ttl || 900, 900)) * 1000 };
    return tokenCache.value;
  }

  async function getSubscription(productId, purchaseId) {
    if (!settings.products.has(productId)) return { error: 'UNKNOWN_PRODUCT' };
    if (!UUID.test(purchaseId || '')) return { error: 'INVALID_PURCHASE_ID' };
    if (!settings.packageName || !/^[A-Za-z0-9_.]+$/.test(settings.packageName)) return { error: 'RUSTORE_PACKAGE_NOT_CONFIGURED' };
    const tier = settings.products.get(productId);
    const token = await getPublicToken();
    const prefix = settings.sandbox ? '/public/sandbox/v5/subscription/' : '/public/v5/subscription/';
    const url = `${API_BASE}${prefix}${encodeURIComponent(settings.packageName)}/${encodeURIComponent(productId)}/${encodeURIComponent(purchaseId)}`;
    const response = await fetchImpl(url, {
      headers: { 'Public-Token': token },
      signal: AbortSignal.timeout(10_000),
    });
    if (response.status === 404) return { error: 'PURCHASE_NOT_FOUND' };
    if (!response.ok) throw new Error('RUSTORE_VALIDATION_HTTP_ERROR');
    const payload = await response.json();
    if (payload.code !== 'OK' || !payload.body) return { error: 'PURCHASE_NOT_VALID' };
    const body = payload.body;
    const expiresAt = Number(body.expiryTimeMillis);
    const startsAt = Number(body.startTimeMillis);
    if (!Number.isFinite(expiresAt) || !Number.isFinite(startsAt) || expiresAt <= Date.now()) return { error: 'SUBSCRIPTION_EXPIRED' };
    if (body.paymentState === 0) return { error: 'PAYMENT_PENDING' };
    if (body.externalAccountId && body.externalAccountId !== undefined) {
      // The SDK purchase must set appUserId to the authenticated MOMENTO user ID.
      return { tier, productId, purchaseId, expiresAt: new Date(expiresAt), startsAt: new Date(startsAt), externalAccountId: body.externalAccountId };
    }
    return { tier, productId, purchaseId, expiresAt: new Date(expiresAt), startsAt: new Date(startsAt), externalAccountId: null };
  }

  return { getSubscription };
}

export async function activateRustoreSubscription(pool, userId, productId, purchaseId, options = {}) {
  const env = options.env ?? process.env;
  const tier = mapRustoreProduct(productId, env);
  if (!tier) return { error: 'UNKNOWN_PRODUCT' };
  const api = options.api ?? createRustoreApi(options);
  const verified = await api.getSubscription(productId, purchaseId);
  if (verified.error) return verified;
  if (verified.externalAccountId !== userId) return { error: 'PURCHASE_ACCOUNT_MISMATCH' };
  const referenceHash = createHash('sha256').update(`rustore:${purchaseId}`).digest();
  const client = typeof pool.connect === 'function' ? await pool.connect() : null;
  const db = client ?? pool;
  try {
    if (client) await db.query('BEGIN');
    const result = await db.query(
      `INSERT INTO user_entitlements(user_id,tier,source,status,source_reference_hash,started_at,expires_at,updated_at)
       VALUES($1,$2,'RUSTORE','ACTIVE',$3,$4,$5,now())
       ON CONFLICT(user_id) DO UPDATE SET tier=EXCLUDED.tier,source=EXCLUDED.source,status='ACTIVE',
         source_reference_hash=EXCLUDED.source_reference_hash,started_at=EXCLUDED.started_at,
         expires_at=EXCLUDED.expires_at,updated_at=now()
       WHERE user_entitlements.source='RUSTORE'
          OR user_entitlements.status IN ('EXPIRED','REVOKED')
       RETURNING tier,source,status,expires_at`,
      [userId, tier, referenceHash, verified.startsAt, verified.expiresAt],
    );
    if (!result.rowCount) {
      if (client) await db.query('ROLLBACK');
      return { error: 'ENTITLEMENT_SOURCE_CONFLICT' };
    }
    if (client) await db.query('COMMIT');
    return { entitlement: result.rows[0] };
  } catch (error) {
    if (client) await db.query('ROLLBACK').catch(() => {});
    if (error.code === '23505') return { error: 'PURCHASE_ALREADY_CLAIMED' };
    throw error;
  } finally {
    client?.release();
  }
}
