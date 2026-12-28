ALTER TABLE safety_reports ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES users(id);
ALTER TABLE safety_reports ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ;
ALTER TABLE safety_reports ADD COLUMN IF NOT EXISTS resolution_note VARCHAR(500);
CREATE INDEX IF NOT EXISTS safety_reports_open_queue_idx
  ON safety_reports(status, created_at ASC) WHERE status = 'OPEN';
