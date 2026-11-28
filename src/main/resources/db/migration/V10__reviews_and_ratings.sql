CREATE TABLE roommate_experiences (
    id UUID PRIMARY KEY,
    first_user_id UUID NOT NULL REFERENCES users (id),
    second_user_id UUID NOT NULL REFERENCES users (id),
    listing_id UUID REFERENCES listings (id) ON DELETE SET NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(24) NOT NULL,
    first_confirmed_at TIMESTAMP(6),
    second_confirmed_at TIMESTAMP(6),
    first_completed_at TIMESTAMP(6),
    second_completed_at TIMESTAMP(6),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_roommate_experience_pair_dates UNIQUE (first_user_id, second_user_id, start_date, end_date),
    CONSTRAINT ck_roommate_experience_pair CHECK (CAST(first_user_id AS VARCHAR(36)) < CAST(second_user_id AS VARCHAR(36))),
    CONSTRAINT ck_roommate_experience_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_roommate_experience_status CHECK (
        (status = 'PENDING_CONFIRMATION' AND
            ((first_confirmed_at IS NULL AND second_confirmed_at IS NOT NULL)
             OR (first_confirmed_at IS NOT NULL AND second_confirmed_at IS NULL))
            AND first_completed_at IS NULL AND second_completed_at IS NULL)
        OR (status = 'CONFIRMED' AND first_confirmed_at IS NOT NULL AND second_confirmed_at IS NOT NULL
            AND (first_completed_at IS NULL OR second_completed_at IS NULL))
        OR (status = 'COMPLETED' AND first_confirmed_at IS NOT NULL AND second_confirmed_at IS NOT NULL
            AND first_completed_at IS NOT NULL AND second_completed_at IS NOT NULL)
        OR status = 'CANCELLED'
    )
);
CREATE INDEX ix_roommate_experiences_second_user ON roommate_experiences (second_user_id);
CREATE INDEX ix_roommate_experiences_listing ON roommate_experiences (listing_id);

CREATE TABLE reviews (
    id UUID PRIMARY KEY,
    experience_id UUID NOT NULL REFERENCES roommate_experiences (id),
    reviewer_id UUID NOT NULL REFERENCES users (id),
    reviewed_user_id UUID NOT NULL REFERENCES users (id),
    rating INTEGER NOT NULL,
    comment VARCHAR(2000),
    status VARCHAR(24) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_reviews_experience_reviewer UNIQUE (experience_id, reviewer_id),
    CONSTRAINT ck_reviews_not_self CHECK (reviewer_id <> reviewed_user_id),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_status CHECK (status IN ('PENDING', 'PUBLISHED', 'HIDDEN'))
);
CREATE INDEX ix_reviews_written ON reviews (reviewer_id, created_at DESC, id);
CREATE INDEX ix_reviews_public ON reviews (reviewed_user_id, status, created_at DESC, id);
CREATE INDEX ix_reviews_rating_summary ON reviews (reviewed_user_id, status, rating);
CREATE INDEX ix_reviews_moderation_queue ON reviews (status, created_at DESC, id);

CREATE TABLE review_moderation_actions (
    id UUID PRIMARY KEY,
    review_id UUID NOT NULL REFERENCES reviews (id),
    administrator_id UUID NOT NULL REFERENCES users (id),
    previous_status VARCHAR(24) NOT NULL,
    decision VARCHAR(24) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT ck_review_moderation_decision CHECK (previous_status IN ('PENDING', 'PUBLISHED', 'HIDDEN')
        AND decision IN ('PUBLISHED', 'HIDDEN')
        AND LENGTH(TRIM(reason)) >= 10)
);
CREATE INDEX ix_review_moderation_review ON review_moderation_actions (review_id, created_at);
CREATE INDEX ix_review_moderation_administrator ON review_moderation_actions (administrator_id);

CREATE TABLE review_reports (
    id UUID PRIMARY KEY,
    review_id UUID NOT NULL REFERENCES reviews (id),
    reporting_user_id UUID NOT NULL REFERENCES users (id),
    reason VARCHAR(24) NOT NULL,
    details VARCHAR(1000),
    created_at TIMESTAMP(6) NOT NULL,
    status VARCHAR(24) NOT NULL,
    resolution_id UUID REFERENCES review_moderation_actions (id),
    CONSTRAINT uq_review_reports_user UNIQUE (review_id, reporting_user_id),
    CONSTRAINT ck_review_reports_reason CHECK (reason IN ('HARASSMENT', 'SPAM', 'FALSE_INFORMATION', 'OTHER')),
    CONSTRAINT ck_review_reports_status CHECK ((status = 'OPEN' AND resolution_id IS NULL)
        OR (status = 'RESOLVED' AND resolution_id IS NOT NULL))
);
CREATE INDEX ix_review_reports_queue ON review_reports (status, created_at DESC, id);
CREATE INDEX ix_review_reports_reporter ON review_reports (reporting_user_id);
CREATE INDEX ix_review_reports_resolution ON review_reports (resolution_id);
