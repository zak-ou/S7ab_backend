CREATE TABLE user_profiles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    bio VARCHAR(1000),
    city VARCHAR(100) NOT NULL,
    profile_type VARCHAR(24) NOT NULL,
    profile_picture_key VARCHAR(512),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_user_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_user_profiles_user UNIQUE (user_id),
    CONSTRAINT ck_user_profiles_city CHECK (LENGTH(TRIM(city)) > 0),
    CONSTRAINT ck_user_profiles_type CHECK (profile_type IN ('STUDENT', 'INTERN', 'PROFESSIONAL'))
);

CREATE TABLE roommate_preferences (
    id UUID PRIMARY KEY,
    profile_id UUID NOT NULL,
    budget_min NUMERIC(12, 2) NOT NULL,
    budget_max NUMERIC(12, 2) NOT NULL,
    preferred_city VARCHAR(100) NOT NULL,
    smoking_preference VARCHAR(24) NOT NULL,
    pets_preference VARCHAR(24) NOT NULL,
    lifestyle_preference VARCHAR(24) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_roommate_preferences_profile FOREIGN KEY (profile_id) REFERENCES user_profiles (id) ON DELETE CASCADE,
    CONSTRAINT uq_roommate_preferences_profile UNIQUE (profile_id),
    CONSTRAINT ck_roommate_preferences_budgets
        CHECK (budget_min >= 0 AND budget_min <= budget_max AND budget_max <= 9999999999.99),
    CONSTRAINT ck_roommate_preferences_city CHECK (LENGTH(TRIM(preferred_city)) > 0),
    CONSTRAINT ck_roommate_preferences_smoking
        CHECK (smoking_preference IN ('ANY', 'SMOKE_FREE', 'SMOKING_ALLOWED')),
    CONSTRAINT ck_roommate_preferences_pets
        CHECK (pets_preference IN ('ANY', 'PET_FREE', 'PET_FRIENDLY')),
    CONSTRAINT ck_roommate_preferences_lifestyle CHECK (lifestyle_preference IN ('ANY', 'QUIET', 'SOCIAL'))
);
