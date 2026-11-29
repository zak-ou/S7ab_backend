CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(160) NOT NULL,
    message VARCHAR(500) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    target_url VARCHAR(300) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT ck_notification_type CHECK (type IN (
        'MESSAGE_RECEIVED', 'VISIT_REQUEST', 'VERIFICATION_APPROVED', 'VERIFICATION_REJECTED',
        'NEW_REVIEW', 'NEW_EXPENSE', 'EXPENSE_SETTLEMENT', 'LISTING_FAVORITED'
    ))
);
CREATE INDEX ix_notifications_recipient_date ON notifications (recipient_id, created_at DESC, id);
CREATE INDEX ix_notifications_recipient_read_date ON notifications (recipient_id, is_read, created_at DESC, id);
