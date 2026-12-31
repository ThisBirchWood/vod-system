-- When a clip/vod is soft-deleted, deleted_at is set; otherwise it is null
ALTER TABLE clips ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE vods ADD COLUMN deleted_at TIMESTAMPTZ;
