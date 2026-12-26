-- Server-authoritative subscription entitlements.
-- Paid entitlements are written only by trusted server-side purchase validation
-- or operator tooling; Android clients must never write this table directly.
CREATE TABLE user_entitlements (
  user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  tier VARCHAR(16) NOT NULL CHECK (tier IN ('PLUS', 'PRO', 'PRO_MAX')),
  source VARCHAR(16) NOT NULL CHECK (source IN ('GOOGLE_PLAY', 'RUSTORE', 'APPLE', 'PROMO', 'ADMIN')),
  status VARCHAR(12) NOT NULL CHECK (status IN ('ACTIVE', 'GRACE', 'EXPIRED', 'REVOKED', 'PENDING')),
  source_reference_hash BYTEA UNIQUE,
  started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (status IN ('EXPIRED', 'REVOKED') OR expires_at > started_at)
);
CREATE INDEX user_entitlements_active_idx
  ON user_entitlements(user_id, expires_at DESC)
  WHERE status IN ('ACTIVE', 'GRACE');

-- Expand the media schema ceiling to the maximum Pro Max duration.
-- Per-user limits remain enforced by the authenticated API before insertion.
ALTER TABLE media_assets DROP CONSTRAINT IF EXISTS media_assets_duration_ms_check;
ALTER TABLE media_assets ADD CONSTRAINT media_assets_duration_ms_check
  CHECK (duration_ms IS NULL OR duration_ms BETWEEN 1 AND 10000);
ALTER TABLE moments DROP CONSTRAINT IF EXISTS moments_duration_ms_check;
ALTER TABLE moments ADD CONSTRAINT moments_duration_ms_check
  CHECK (duration_ms BETWEEN 1 AND 10000);
