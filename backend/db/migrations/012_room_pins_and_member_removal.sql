-- Pinned moments are scoped to a room and can only reference moments already shared there.
CREATE TABLE space_pinned_moments (
  space_id UUID NOT NULL REFERENCES spaces(id) ON DELETE CASCADE,
  moment_id UUID NOT NULL,
  pinned_by UUID NOT NULL REFERENCES users(id),
  position SMALLINT NOT NULL CHECK(position BETWEEN 0 AND 49),
  pinned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(space_id,moment_id),
  UNIQUE(space_id,position),
  FOREIGN KEY(moment_id,space_id) REFERENCES moment_audiences(moment_id,space_id) ON DELETE CASCADE
);
CREATE INDEX space_pinned_moments_order_idx ON space_pinned_moments(space_id,position,pinned_at);
