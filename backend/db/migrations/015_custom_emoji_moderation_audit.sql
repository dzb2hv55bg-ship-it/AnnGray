-- Audit platform-level custom emoji moderation decisions.
ALTER TABLE moderation_actions
  ADD COLUMN custom_emoji_id UUID REFERENCES custom_emojis(id) ON DELETE SET NULL;
CREATE INDEX custom_emojis_pending_queue_idx
  ON custom_emojis(created_at,id) WHERE moderation='PENDING' AND deleted_at IS NULL;
