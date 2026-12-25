export const MOMENTO_PLANS = Object.freeze({
  FREE: Object.freeze({ tier: 'FREE', maxDurationMs: 2000 }),
  PLUS: Object.freeze({ tier: 'PLUS', maxDurationMs: 5000 }),
  PRO: Object.freeze({ tier: 'PRO', maxDurationMs: 7000 }),
  PRO_MAX: Object.freeze({ tier: 'PRO_MAX', maxDurationMs: 10000 }),
});

export function getPlanLimits(tier) {
  return MOMENTO_PLANS[tier] ?? MOMENTO_PLANS.FREE;
}

// Only the server-side entitlement record can unlock a paid duration.
// No client-supplied plan or duration value is accepted here.
export async function getEffectiveEntitlement(pool, userId) {
  const result = await pool.query(
    `SELECT tier FROM user_entitlements
      WHERE user_id = $1
        AND status IN ('ACTIVE', 'GRACE')
        AND (expires_at IS NULL OR expires_at > now())
      ORDER BY CASE status WHEN 'ACTIVE' THEN 0 ELSE 1 END, updated_at DESC
      LIMIT 1`,
    [userId],
  );
  const tier = result.rows?.[0]?.tier;
  const limits = getPlanLimits(tier);
  return { tier: limits.tier, maxDurationMs: limits.maxDurationMs };
}

export function isDurationAllowed(durationMs, maxDurationMs) {
  return Number.isInteger(durationMs) &&
    Number.isInteger(maxDurationMs) &&
    durationMs >= 2000 &&
    [2000, 5000, 7000, 10000].includes(maxDurationMs) &&
    durationMs <= maxDurationMs;
}
