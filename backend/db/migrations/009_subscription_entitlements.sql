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
  expires_at TIMESTAMPTZ,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (expires_at IS NULL OR expires_at > started_at)
);
CREATE INDEX user_entitlements_active_idx
  ON user_entitlements(user_id, expires_at DESC)
  WHERE status IN ('ACTIVE', 'GRACE');
