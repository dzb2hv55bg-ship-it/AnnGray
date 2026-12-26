import test from 'node:test';
import assert from 'node:assert/strict';
import { getPlanLimits, getEffectiveEntitlement, isDurationAllowed } from '../src/entitlements.js';

test('plan limits include the subscription emoji allowances without changing video limits', () => {
  assert.deepEqual(getPlanLimits('FREE'), {
    tier:'FREE', maxDurationMs:2000, customEmojiLimit:0,
    canUseCustomEmojis:false, canCreateRoomEmojiPacks:false,
  });
  assert.deepEqual(getPlanLimits('PLUS'), {
    tier:'PLUS', maxDurationMs:5000, customEmojiLimit:10,
    canUseCustomEmojis:true, canCreateRoomEmojiPacks:true,
  });
  assert.deepEqual(getPlanLimits('PRO'), {
    tier:'PRO', maxDurationMs:7000, customEmojiLimit:50,
    canUseCustomEmojis:true, canCreateRoomEmojiPacks:true,
  });
  assert.deepEqual(getPlanLimits('PRO_MAX'), {
    tier:'PRO_MAX', maxDurationMs:10000, customEmojiLimit:100,
    canUseCustomEmojis:true, canCreateRoomEmojiPacks:true,
  });
  assert.deepEqual(getPlanLimits('CLIENT_SENT_FAKE_TIER'), getPlanLimits('FREE'));
});

test('duration policy enforces each tier boundary', () => {
  for (const [tier, max] of Object.entries({FREE:2000,PLUS:5000,PRO:7000,PRO_MAX:10000})) {
    assert.equal(isDurationAllowed(max, max), true, tier);
    assert.equal(isDurationAllowed(max + 1, max), false, tier);
    assert.equal(isDurationAllowed(1999, max), false, tier);
  }
  assert.equal(isDurationAllowed(5000, 6000), false);
  assert.equal(isDurationAllowed(5000.5, 7000), false);
});

test('missing entitlement defaults to Free including no custom emojis', async () => {
  let captured;
  const pool = {query: async (sql,args) => {captured={sql,args};return {rows:[]};}};
  assert.deepEqual(await getEffectiveEntitlement(pool,'user-1'), getPlanLimits('FREE'));
  assert.deepEqual(captured.args,['user-1']);
  assert.match(captured.sql,/status IN \\('ACTIVE', 'GRACE'\\)/);
  assert.match(captured.sql,/expires_at > now\\(\\)/);
});

test('valid paid entitlement is resolved from the server database', async () => {
  const pool = {query: async () => ({rows:[{tier:'PRO'}]})};
  assert.deepEqual(await getEffectiveEntitlement(pool,'user-1'), getPlanLimits('PRO'));
});

test('unknown database tier fails closed to Free', async () => {
  const pool = {query: async () => ({rows:[{tier:'UNRECOGNIZED'}]})};
  assert.deepEqual(await getEffectiveEntitlement(pool,'user-1'), getPlanLimits('FREE'));
});
