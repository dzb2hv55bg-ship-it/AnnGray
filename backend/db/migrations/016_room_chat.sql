-- Persistent, room-scoped chat. Membership and block checks are enforced by the API.
CREATE TABLE room_chat_messages (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  space_id UUID NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  author_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  body VARCHAR(500) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  deleted_at TIMESTAMPTZ,
  CHECK (char_length(btrim(body)) BETWEEN 1 AND 500)
);
CREATE INDEX room_chat_messages_timeline_idx
  ON room_chat_messages(space_id,created_at DESC,id DESC)
  WHERE deleted_at IS NULL;
CREATE INDEX room_chat_messages_author_rate_idx
  ON room_chat_messages(space_id,author_id,created_at DESC);
