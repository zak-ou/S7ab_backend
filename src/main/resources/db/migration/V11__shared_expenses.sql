CREATE TABLE shared_households (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    created_by UUID NOT NULL REFERENCES users (id),
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT ck_household_name CHECK (LENGTH(TRIM(name)) > 0)
);
CREATE INDEX ix_households_creator ON shared_households (created_by);

CREATE TABLE household_members (
    id UUID PRIMARY KEY,
    household_id UUID NOT NULL REFERENCES shared_households (id),
    user_id UUID NOT NULL REFERENCES users (id),
    role VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    joined_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_household_member_user UNIQUE (household_id, user_id),
    CONSTRAINT uq_household_member_household_id UNIQUE (household_id, id),
    CONSTRAINT ck_household_member_role CHECK (role IN ('ADMIN', 'MEMBER')),
    CONSTRAINT ck_household_member_status CHECK (status IN ('ACTIVE', 'LEFT'))
);
CREATE INDEX ix_household_members_user ON household_members (user_id, status, household_id);
CREATE INDEX ix_household_members_roster ON household_members (household_id, status, joined_at, id);

CREATE TABLE expenses (
    id UUID PRIMARY KEY,
    household_id UUID NOT NULL REFERENCES shared_households (id),
    paid_by UUID NOT NULL REFERENCES users (id),
    title VARCHAR(160) NOT NULL,
    category VARCHAR(24) NOT NULL,
    amount NUMERIC(12,2) NOT NULL,
    expense_date DATE NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_expense_household_id UNIQUE (household_id, id),
    CONSTRAINT fk_expense_payer_member FOREIGN KEY (household_id, paid_by)
        REFERENCES household_members (household_id, user_id),
    CONSTRAINT ck_expense_title CHECK (LENGTH(TRIM(title)) > 0),
    CONSTRAINT ck_expense_category CHECK (category IN ('RENT', 'ELECTRICITY', 'WATER', 'INTERNET', 'GROCERIES', 'OTHER')),
    CONSTRAINT ck_expense_amount CHECK (amount > 0)
);
CREATE INDEX ix_expenses_household_date ON expenses (household_id, expense_date DESC, created_at DESC, id);
CREATE INDEX ix_expenses_household_payer ON expenses (household_id, paid_by);

CREATE TABLE expense_shares (
    id UUID PRIMARY KEY,
    household_id UUID NOT NULL,
    expense_id UUID NOT NULL,
    member_id UUID NOT NULL,
    share_amount NUMERIC(12,2) NOT NULL,
    settled_amount NUMERIC(12,2) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uq_expense_share_member UNIQUE (expense_id, member_id),
    CONSTRAINT fk_expense_share_expense FOREIGN KEY (household_id, expense_id)
        REFERENCES expenses (household_id, id),
    CONSTRAINT fk_expense_share_member FOREIGN KEY (household_id, member_id)
        REFERENCES household_members (household_id, id),
    CONSTRAINT ck_expense_share_amounts CHECK (share_amount >= 0 AND settled_amount >= 0 AND settled_amount <= share_amount)
);
CREATE INDEX ix_expense_shares_household_member ON expense_shares (household_id, member_id, expense_id);

CREATE TABLE settlements (
    id UUID PRIMARY KEY,
    household_id UUID NOT NULL REFERENCES shared_households (id),
    payer_id UUID NOT NULL REFERENCES users (id),
    receiver_id UUID NOT NULL REFERENCES users (id),
    amount NUMERIC(12,2) NOT NULL,
    settlement_date DATE NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_settlement_payer_member FOREIGN KEY (household_id, payer_id)
        REFERENCES household_members (household_id, user_id),
    CONSTRAINT fk_settlement_receiver_member FOREIGN KEY (household_id, receiver_id)
        REFERENCES household_members (household_id, user_id),
    CONSTRAINT ck_settlement_participants CHECK (payer_id <> receiver_id),
    CONSTRAINT ck_settlement_amount CHECK (amount > 0)
);
CREATE INDEX ix_settlements_household_date ON settlements (household_id, settlement_date DESC, created_at DESC, id);
CREATE INDEX ix_settlements_household_payer ON settlements (household_id, payer_id);
CREATE INDEX ix_settlements_household_receiver ON settlements (household_id, receiver_id);
