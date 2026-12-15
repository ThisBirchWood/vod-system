-- When the user last chose their username; NULL until their first change, which is exempt from the cooldown
ALTER TABLE users ADD COLUMN username_changed_at TIMESTAMPTZ;
