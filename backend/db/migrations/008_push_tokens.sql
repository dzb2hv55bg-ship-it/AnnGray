-- FCM push tokens per device; one active token per user+device.
CREATE TABLE IF NOT EXISTS push_tokens (
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id TEXT NOT NULL,
  fcm_token TEXT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(user_id, device_id)
);
CREATE INDEX IF NOT EXISTS push_tokens_user_idx ON push_tokens(user_id);
