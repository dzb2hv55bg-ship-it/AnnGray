-- Server-backed profile identity and privacy controls.
ALTER TABLE users ADD COLUMN IF NOT EXISTS bio VARCHAR(160) NOT NULL DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS profile_visibility VARCHAR(16) NOT NULL DEFAULT 'PUBLIC';
ALTER TABLE users ADD COLUMN IF NOT EXISTS dm_policy VARCHAR(16) NOT NULL DEFAULT 'EVERYONE';
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_profile_visibility_check;
ALTER TABLE users ADD CONSTRAINT users_profile_visibility_check
  CHECK (profile_visibility IN ('PUBLIC','FRIENDS','PRIVATE'));
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_dm_policy_check;
ALTER TABLE users ADD CONSTRAINT users_dm_policy_check
  CHECK (dm_policy IN ('EVERYONE','FRIENDS','NOBODY'));
