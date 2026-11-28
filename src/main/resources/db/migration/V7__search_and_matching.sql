ALTER TABLE listings ADD COLUMN lifestyle VARCHAR(24);
ALTER TABLE listings ADD CONSTRAINT ck_listings_lifestyle CHECK (lifestyle IN ('QUIET', 'SOCIAL'));

ALTER TABLE roommate_preferences ADD COLUMN desired_move_in_date DATE;
ALTER TABLE roommate_preferences ADD COLUMN preferred_neighborhood VARCHAR(120);
ALTER TABLE roommate_preferences ADD CONSTRAINT ck_roommate_preferences_neighborhood
    CHECK (LENGTH(TRIM(preferred_neighborhood)) > 0);

CREATE INDEX ix_listings_owner_status_created ON listings (owner_id, status, created_at DESC, id);
