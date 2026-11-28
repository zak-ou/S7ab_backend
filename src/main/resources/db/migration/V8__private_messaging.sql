CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL,
    first_user_id UUID NOT NULL,
    second_user_id UUID NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_conversations_listing FOREIGN KEY (listing_id) REFERENCES listings (id),
    CONSTRAINT fk_conversations_first_user FOREIGN KEY (first_user_id) REFERENCES users (id),
    CONSTRAINT fk_conversations_second_user FOREIGN KEY (second_user_id) REFERENCES users (id),
    CONSTRAINT uq_conversations_listing_pair UNIQUE (listing_id, first_user_id, second_user_id),
    CONSTRAINT ck_conversations_sorted_pair CHECK (CAST(first_user_id AS VARCHAR(36)) < CAST(second_user_id AS VARCHAR(36))),
    CONSTRAINT ck_conversations_activity CHECK (updated_at >= created_at)
);

CREATE TABLE conversation_participants (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    user_id UUID NOT NULL,
    participant_slot INTEGER NOT NULL,
    joined_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    last_read_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT fk_conversation_participants_conversation FOREIGN KEY (conversation_id) REFERENCES conversations (id),
    CONSTRAINT fk_conversation_participants_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uq_conversation_participants_user UNIQUE (conversation_id, user_id),
    CONSTRAINT uq_conversation_participants_slot UNIQUE (conversation_id, participant_slot),
    CONSTRAINT ck_conversation_participants_slot CHECK (participant_slot IN (1, 2)),
    CONSTRAINT ck_conversation_participants_read CHECK (last_read_at IS NULL OR last_read_at >= joined_at)
);

CREATE TABLE messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    sender_id UUID NOT NULL,
    content VARCHAR(4000),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    deleted_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT fk_messages_sender_participates FOREIGN KEY (conversation_id, sender_id)
        REFERENCES conversation_participants (conversation_id, user_id),
    CONSTRAINT uq_messages_conversation_time UNIQUE (conversation_id, created_at),
    CONSTRAINT ck_messages_content CHECK (
        (deleted_at IS NULL AND content IS NOT NULL AND LENGTH(TRIM(content)) > 0)
        OR (deleted_at IS NOT NULL AND content IS NULL)
    ),
    CONSTRAINT ck_messages_timestamps CHECK (
        updated_at >= created_at AND (deleted_at IS NULL OR deleted_at = updated_at)
    )
);

CREATE INDEX ix_conversation_participants_inbox ON conversation_participants (user_id, conversation_id);
CREATE INDEX ix_conversations_first_user ON conversations (first_user_id);
CREATE INDEX ix_conversations_second_user ON conversations (second_user_id);
