-- Clips and VoDs are private (owner-only) unless the owner makes them public
ALTER TABLE clips ADD COLUMN is_public BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE vods ADD COLUMN is_public BOOLEAN NOT NULL DEFAULT FALSE;
