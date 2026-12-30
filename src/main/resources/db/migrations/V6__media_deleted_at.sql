-- When a clip/vod is deleted, set_deleted is set. If it's not set for deletion, set_deleted is null
ALTER TABLE clips ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE vods ADD COLUMN deleted_at TIMESTAMPTZ;
