-- Efficiently calculate each account's active original-media storage usage.
-- Quotas are enforced transactionally by the authenticated upload path.
CREATE INDEX media_assets_owner_storage_idx
  ON media_assets (owner_id) INCLUDE (byte_size)
  WHERE deleted_at IS NULL AND status <> 'DELETED';
