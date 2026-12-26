import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import { createRustoreApi, mapRustoreProduct, activateRustoreSubscription } from '../src/rustore-payments.js';

const env = {
  RUSTORE_API_KEY_ID: 'test-key-id',
  RUSTORE_API_PRIVATE_KEY: '',
  RUSTORE_PACKAGE_NAME: 'ru.momento.app',
  RUSTORE_PRODUCT_PLUS_ID: 'momento_plus_month',
  RUSTORE_PRODUCT_PRO_ID: 'momento_pro_month',
  RUSTORE_PRODUCT_PRO_MAX_ID: 'momento_pro_max_month',
};

test('RuStore product catalog maps only server-configured product IDs', () => {
  assert.equal(mapRustoreProduct('momento_plus_month', env), 'PLUS');
  assert.equal(mapRustoreProduct('momento_pro_month', env), 'PRO');
  assert.equal(mapRustoreProduct('momento_pro_max_month', env), 'PRO_MAX');
  assert.equal(mapRustoreProduct('PRO_MAX', env), null);
});

test('RuStore API obtains a short-lived JWE and validates subscription ownership data', async () => {
  const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const testEnv = { ...env, RUSTORE_API_PRIVATE_KEY: privateKey.export({ type: 'pkcs8', format: 'pem' }).toString() };
  const requests = [];
  const api = createRustoreApi({
    env: testEnv,
    now: () => new Date('2026-12-26T12:00:00.000Z'),
    fetchImpl: async (url, options) => {
      requests.push({ url, options });
      if (url.endsWith('/public/auth/')) return { ok: true, json: async () => ({ code: 'OK', body: { jwe: 'signed-jwe', ttl: 900 } }) };
      return { ok: true, json: async () => ({ code: 'OK', body: {
        startTimeMillis: String(Date.parse('2026-12-01T00:00:00Z')),
        expiryTimeMillis: String(Date.parse('2027-01-01T00:00:00Z')),
        paymentState: 1,
        externalAccountId: 'user-123',
      } }) };
    },
  });
  const result = await api.getSubscription('momento_plus_month', 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa');
  assert.equal(result.tier, 'PLUS');
  assert.equal(result.externalAccountId, 'user-123');
  assert.equal(requests.length, 2);
  const authBody = JSON.parse(requests[0].options.body);
  assert.equal(authBody.keyId, 'test-key-id');
  assert.ok(authBody.signature.length > 100);
  assert.equal(requests[1].options.headers['Public-Token'], 'signed-jwe');
  assert.match(requests[1].url, /momento_plus_month/);
});

test('RuStore purchase validation rejects unknown products and account mismatches', async () => {
  assert.deepEqual(await activateRustoreSubscription({}, 'user-123', 'PRO_MAX', 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', { env }),
    { error: 'UNKNOWN_PRODUCT' });
  const api = { getSubscription: async () => ({
    tier: 'PLUS', purchaseId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    startsAt: new Date('2026-12-01T00:00:00Z'), expiresAt: new Date('2027-01-01T00:00:00Z'),
    externalAccountId: 'some-other-user',
  }) };
  assert.deepEqual(await activateRustoreSubscription({}, 'user-123', 'momento_plus_month',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', { env, api }), { error: 'PURCHASE_ACCOUNT_MISMATCH' });
});

test('RuStore activation stores only a hashed purchase reference and trusted tier', async () => {
  const calls = [];
  const client = {
    query: async (sql, params) => { calls.push({ sql, params }); return { rowCount: 1, rows: [{ tier: 'PRO', source: 'RUSTORE', status: 'ACTIVE' }] }; },
    release() {},
  };
  const api = { getSubscription: async () => ({
    tier: 'PRO', purchaseId: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    startsAt: new Date('2026-12-01T00:00:00Z'), expiresAt: new Date('2027-01-01T00:00:00Z'),
    externalAccountId: 'user-123',
  }) };
  const result = await activateRustoreSubscription({ connect: async () => client }, 'user-123',
    'momento_pro_month', 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', { env, api });
  assert.equal(result.entitlement.tier, 'PRO');
  assert.equal(calls[0].sql, 'BEGIN');
  assert.match(calls[1].sql, /ON CONFLICT\(user_id\)/);
  assert.equal(calls[1].params[0], 'user-123');
  assert.equal(calls[1].params[1], 'PRO');
  assert.equal(Buffer.isBuffer(calls[1].params[2]), true);
  assert.equal(calls[1].params[2].length, 32);
  assert.equal(calls.at(-1).sql, 'COMMIT');
});
