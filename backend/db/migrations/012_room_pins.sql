-- Pinned moments are scoped to a room, not globally to a moment.
CREATE TABLE room_pins (
  space_id UUID NOT NULL,
  moment_id UUID NOT NULL,
  pinned_by UUID NOT NULL REFERENCES users(id),
  pinned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(space_id,moment_id),
  FOREIGN KEY(moment_id,space_id)
    REFERENCES moment_audiences(moment_id,space_id) ON DELETE CASCADE
);
CREATE INDEX room_pins_timeline_idx ON room_pins(space_id,pinned_at DESC,moment_id DESC);
