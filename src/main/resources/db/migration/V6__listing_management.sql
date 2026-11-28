ALTER TABLE listings DROP CONSTRAINT ck_listings_status;

UPDATE listings SET status = 'ACTIVE' WHERE status = 'PUBLISHED';
UPDATE listings SET status = 'CLOSED' WHERE status = 'ARCHIVED';

ALTER TABLE listings ADD CONSTRAINT ck_listings_status
    CHECK (status IN ('DRAFT', 'ACTIVE', 'PAUSED', 'CLOSED'));
ALTER TABLE listings ADD CONSTRAINT ck_listings_budget_finite
    CHECK (monthly_budget <= 9999999999.99);

CREATE INDEX ix_listings_status_type_budget ON listings (status, listing_type, monthly_budget);
CREATE INDEX ix_listings_status_budget ON listings (status, monthly_budget, id);
CREATE INDEX ix_listings_status_created ON listings (status, created_at DESC, id);
