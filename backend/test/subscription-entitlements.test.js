import test from 'node:test';
import assert from 'node:assert/strict';
import { getPlanLimits, isDurationAllowed } from '../src/entitlements.js';

test('subscription catalog preserves moment duration and custom emoji limits', () => {
  assert.deepEqual(
    ['FREE', 'PLUS', 'PRO', 'PRO_MAX'].map(tier => {
      const plan = getPlanLimits(tier);
      return [plan.maxDurationMs, plan.customEmojiLimit];
    }),
    [[2000, 0], [5000, 5], [7000, 10], [10000, 25]],
  );
});

test('Free keeps core baseline and has no paid creator entitlements', () => {
  const plan = getPlanLimits('FREE');
  assert.equal(plan.canUseCustomEmojis, false);
  assert.equal(plan.scheduledPublicationLimit, 0);
  assert.equal(plan.analyticsLevel, 'BASIC');
  assert.equal(plan.canExportFullArchive, false);
  assert.equal(plan.storageQuotaBytes, 5 * 1024 ** 3);
  assert.equal(plan.offlineCacheBytes, 256 * 1024 ** 2);
});

test('Plus, Pro and Pro Max receive progressively larger creator capabilities', () => {
  const plus = getPlanLimits('PLUS');
  const pro = getPlanLimits('PRO');
  const max = getPlanLimits('PRO_MAX');
  assert.ok(plus.storageQuotaBytes < pro.storageQuotaBytes && pro.storageQuotaBytes < max.storageQuotaBytes);
  assert.ok(plus.offlineCacheBytes < pro.offlineCacheBytes && pro.offlineCacheBytes < max.offlineCacheBytes);
  assert.equal(plus.scheduledPublicationLimit, 0);
  assert.equal(pro.scheduledPublicationLimit, 50);
  assert.equal(max.scheduledPublicationLimit, 200);
  assert.equal(pro.familyPlanAvailable, true);
  assert.equal(max.familySeatsIncluded, 5);
  assert.equal(max.canExportFullArchive, true);
});

test('unknown tiers fail closed to Free', () => {
  assert.deepEqual(getPlanLimits('UNKNOWN'), getPlanLimits('FREE'));
});

test('moment duration remains bounded by the selected server plan', () => {
  assert.equal(isDurationAllowed(2000, 2000), true);
  assert.equal(isDurationAllowed(2001, 2000), false);
  assert.equal(isDurationAllowed(5000, 5000), true);
  assert.equal(isDurationAllowed(7000, 7000), true);
  assert.equal(isDurationAllowed(10000, 10000), true);
  assert.equal(isDurationAllowed(11000, 10000), false);
});
