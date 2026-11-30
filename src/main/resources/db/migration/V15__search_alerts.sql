CREATE TABLE search_alerts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    city VARCHAR(100),
    min_budget NUMERIC(12,2),
    max_budget NUMERIC(12,2),
    listing_type VARCHAR(30),
    move_in_date DATE,
    active BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    CONSTRAINT ck_search_alert_budget CHECK (
        (min_budget IS NULL OR min_budget >= 0) AND
        (max_budget IS NULL OR max_budget >= 0) AND
        (min_budget IS NULL OR max_budget IS NULL OR min_budget <= max_budget)
    ),
    CONSTRAINT ck_search_alert_type CHECK (listing_type IN ('OFFER', 'LOOKING_FOR_ROOMMATE'))
);
CREATE INDEX ix_search_alerts_owner_date ON search_alerts (user_id, created_at DESC, id);
CREATE INDEX ix_search_alerts_matching ON search_alerts (active, city, listing_type, id);

CREATE TABLE search_alert_deliveries (
    alert_id UUID NOT NULL REFERENCES search_alerts(id) ON DELETE CASCADE,
    listing_id UUID NOT NULL REFERENCES listings(id) ON DELETE CASCADE,
    PRIMARY KEY (alert_id, listing_id)
);
CREATE INDEX ix_search_alert_deliveries_listing ON search_alert_deliveries (listing_id, alert_id);

ALTER TABLE notification_preferences ADD COLUMN search_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE notifications DROP CONSTRAINT ck_notification_type;
ALTER TABLE notifications ADD CONSTRAINT ck_notification_type CHECK (type IN (
    'MESSAGE_RECEIVED', 'VISIT_REQUEST', 'VERIFICATION_APPROVED', 'VERIFICATION_REJECTED',
    'NEW_REVIEW', 'NEW_EXPENSE', 'EXPENSE_SETTLEMENT', 'LISTING_FAVORITED', 'ACCOUNT_SECURITY', 'SEARCH_ALERT_MATCH'
));
