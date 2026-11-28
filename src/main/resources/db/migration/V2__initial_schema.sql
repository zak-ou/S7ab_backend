CREATE TABLE users (
    id UUID PRIMARY KEY,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    phone_number VARCHAR(32),
    gender VARCHAR(24),
    status VARCHAR(24) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_canonical CHECK (email <> '' AND email = LOWER(TRIM(email))),
    CONSTRAINT ck_users_gender CHECK (gender IN ('WOMAN', 'MAN', 'NON_BINARY', 'OTHER')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'DEACTIVATED'))
);

CREATE TABLE roles (
    id UUID PRIMARY KEY,
    name VARCHAR(64) NOT NULL,
    CONSTRAINT uq_roles_name UNIQUE (name)
);

CREATE TABLE user_roles (
    user_id UUID NOT NULL,
    role_id UUID NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles (id)
);

CREATE TABLE listings (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    title VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    listing_type VARCHAR(24) NOT NULL,
    city VARCHAR(100) NOT NULL,
    neighborhood VARCHAR(120),
    monthly_budget NUMERIC(12, 2) NOT NULL,
    gender_preference VARCHAR(24) NOT NULL,
    lifestyle_preferences TEXT,
    pets_allowed BOOLEAN NOT NULL,
    available_from DATE NOT NULL,
    status VARCHAR(24) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_listings_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT ck_listings_type CHECK (listing_type IN ('OFFER', 'LOOKING_FOR_ROOMMATE')),
    CONSTRAINT ck_listings_budget_positive CHECK (monthly_budget > 0),
    CONSTRAINT ck_listings_gender_preference CHECK (gender_preference IN ('ANY', 'WOMAN', 'MAN', 'NON_BINARY', 'OTHER')),
    CONSTRAINT ck_listings_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'))
);

CREATE TABLE listing_images (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL,
    storage_key VARCHAR(512) NOT NULL,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_listing_images_listing FOREIGN KEY (listing_id) REFERENCES listings (id) ON DELETE CASCADE,
    CONSTRAINT uq_listing_images_order UNIQUE (listing_id, display_order),
    CONSTRAINT ck_listing_images_order CHECK (display_order >= 0)
);

CREATE TABLE verification_documents (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    document_type VARCHAR(64) NOT NULL,
    storage_key VARCHAR(512) NOT NULL,
    status VARCHAR(24) NOT NULL,
    submitted_at TIMESTAMP(6) NOT NULL,
    reviewed_at TIMESTAMP(6),
    CONSTRAINT fk_verification_documents_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_verification_documents_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_verification_documents_review CHECK (
        (status = 'PENDING' AND reviewed_at IS NULL)
        OR (status IN ('APPROVED', 'REJECTED') AND reviewed_at IS NOT NULL AND reviewed_at >= submitted_at)
    )
);

CREATE INDEX ix_user_roles_role ON user_roles (role_id);
CREATE INDEX ix_listings_owner ON listings (owner_id);
CREATE INDEX ix_listings_city_status_budget ON listings (city, status, monthly_budget);
CREATE INDEX ix_verification_documents_user ON verification_documents (user_id);
