-- Custom emoji assets and reactions. Image bytes live in private server media storage.
CREATE TABLE custom_emojis (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  space_id UUID REFERENCES spaces(id) ON DELETE CASCADE,
  shortcode VARCHAR(32) NOT NULL,
  storage_key TEXT NOT NULL UNIQUE,
  mime_type VARCHAR(16) NOT NULL CHECK (mime_type IN ('image/png','image/webp')),
  byte_size INTEGER NOT NULL CHECK (byte_size BETWEEN 1 AND 262144),
  checksum_sha256 BYTEA NOT NULL,
  moderation moderation_state NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted_at TIMESTAMPTZ,
  CHECK (shortcode ~ '^[a-z0-9_]{2,32}$')
);
CREATE UNIQUE INDEX custom_emojis_personal_shortcode_idx
  ON custom_emojis(owner_id,shortcode) WHERE space_id IS NULL AND deleted_at IS NULL;
CREATE UNIQUE INDEX custom_emojis_room_shortcode_idx
  ON custom_emojis(space_id,shortcode) WHERE space_id IS NOT NULL AND deleted_at IS NULL;
CREATE INDEX custom_emojis_owner_idx ON custom_emojis(owner_id,created_at DESC) WHERE deleted_at IS NULL;
ALTER TABLE reactions ALTER COLUMN reaction DROP NOT NULL;
ALTER TABLE reactions ADD COLUMN custom_emoji_id UUID REFERENCES custom_emojis(id) ON DELETE SET NULL;
ALTER TABLE reactions DROP CONSTRAINT IF EXISTS reactions_reaction_check;
ALTER TABLE reactions ADD CONSTRAINT reactions_kind_check CHECK (
  (reaction IN ('HEART','SMILE','WOW') AND custom_emoji_id IS NULL) OR
  (reaction IS NULL AND custom_emoji_id IS NOT NULL)
);
