ALTER TABLE users ADD COLUMN IF NOT EXISTS push_notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX IF NOT EXISTS push_tokens_user_enabled_idx ON push_tokens(user_id) WHERE fcm_token IS NOT NULL;
