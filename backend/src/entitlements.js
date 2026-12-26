const GB = 1024 ** 3;
const MB = 1024 ** 2;

export const MOMENTO_PLANS = Object.freeze({
  FREE: Object.freeze({
    tier: 'FREE',
    maxDurationMs: 2000,
    customEmojiLimit: 0,
    canUseCustomEmojis: false,
    canCreateRoomEmojiPacks: false,
    storageQuotaBytes: 5 * GB,
    offlineCacheBytes: 256 * MB,
    profileThemeLevel: 'BASE',
    filterLevel: 'BASE',
    dayFilmLevel: 'BASIC',
    analyticsLevel: 'BASIC',
    scheduledPublicationLimit: 0,
    roomManagementLevel: 'BASIC',
    familyPlanAvailable: false,
    familySeatsIncluded: 1,
    animatedAvatarLevel: 'NONE',
    exportQuality: 'STANDARD',
    canExportFullArchive: false,
  }),
  PLUS: Object.freeze({
    tier: 'PLUS',
    maxDurationMs: 5000,
    customEmojiLimit: 5,
    canUseCustomEmojis: true,
    canCreateRoomEmojiPacks: true,
    storageQuotaBytes: 25 * GB,
    offlineCacheBytes: 1 * GB,
    profileThemeLevel: 'PLUS',
    filterLevel: 'PLUS',
    dayFilmLevel: 'STYLES',
    analyticsLevel: 'BASIC',
    scheduledPublicationLimit: 0,
    roomManagementLevel: 'PLUS',
    familyPlanAvailable: false,
    familySeatsIncluded: 1,
    animatedAvatarLevel: 'NONE',
    exportQuality: 'HIGH',
    canExportFullArchive: false,
  }),
  PRO: Object.freeze({
    tier: 'PRO',
    maxDurationMs: 7000,
    customEmojiLimit: 10,
    canUseCustomEmojis: true,
    canCreateRoomEmojiPacks: true,
    storageQuotaBytes: 100 * GB,
    offlineCacheBytes: 5 * GB,
    profileThemeLevel: 'PRO',
    filterLevel: 'ALL',
    dayFilmLevel: 'ADVANCED',
    analyticsLevel: 'ADVANCED',
    scheduledPublicationLimit: 50,
    roomManagementLevel: 'ADVANCED',
    familyPlanAvailable: true,
    familySeatsIncluded: 1,
    animatedAvatarLevel: 'STANDARD',
    exportQuality: 'FULL_HD',
    canExportFullArchive: false,
  }),
  PRO_MAX: Object.freeze({
    tier: 'PRO_MAX',
    maxDurationMs: 10000,
    customEmojiLimit: 25,
    canUseCustomEmojis: true,
    canCreateRoomEmojiPacks: true,
    storageQuotaBytes: 500 * GB,
    offlineCacheBytes: 20 * GB,
    profileThemeLevel: 'MAX',
    filterLevel: 'ALL',
    dayFilmLevel: 'MAX',
    analyticsLevel: 'FULL',
    scheduledPublicationLimit: 200,
    roomManagementLevel: 'MAX',
    familyPlanAvailable: true,
    familySeatsIncluded: 5,
    animatedAvatarLevel: 'PREMIUM',
    exportQuality: 'MAX_SOURCE',
    canExportFullArchive: true,
  }),
});

export function getPlanLimits(tier) {
  return MOMENTO_PLANS[tier] ?? MOMENTO_PLANS.FREE;
}

// Only the server-side entitlement record can unlock paid features.
// No client-supplied plan, duration, storage quota, or feature flag is accepted.
export async function getEffectiveEntitlement(pool, userId) {
  const result = await pool.query(
    `SELECT tier FROM user_entitlements
      WHERE user_id = $1
        AND status IN ('ACTIVE', 'GRACE')
        AND expires_at > now()
      ORDER BY CASE status WHEN 'ACTIVE' THEN 0 ELSE 1 END, updated_at DESC
      LIMIT 1`,
    [userId],
  );
  const tier = result.rows?.[0]?.tier;
  return { ...getPlanLimits(tier) };
}

export function isDurationAllowed(durationMs, maxDurationMs) {
  return Number.isInteger(durationMs) &&
    Number.isInteger(maxDurationMs) &&
    durationMs >= 2000 &&
    [2000, 5000, 7000, 10000].includes(maxDurationMs) &&
    durationMs <= maxDurationMs;
}
