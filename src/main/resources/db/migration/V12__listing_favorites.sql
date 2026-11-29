CREATE TABLE listing_favorites (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    listing_id UUID NOT NULL,
    title VARCHAR(160) NOT NULL,
    saved_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_listing_favorites_user_listing UNIQUE (user_id, listing_id)
);
CREATE INDEX ix_listing_favorites_user_saved ON listing_favorites (user_id, saved_at DESC, id);
