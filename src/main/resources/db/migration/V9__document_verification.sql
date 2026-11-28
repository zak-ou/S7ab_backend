ALTER TABLE verification_documents ADD COLUMN legacy_document_type VARCHAR(64);
ALTER TABLE verification_documents ADD COLUMN content_type VARCHAR(32);
ALTER TABLE verification_documents ADD COLUMN reviewed_by UUID;
ALTER TABLE verification_documents ADD COLUMN rejection_reason VARCHAR(500);
ALTER TABLE verification_documents ADD COLUMN pending_slot INTEGER;

UPDATE verification_documents
SET legacy_document_type = document_type, document_type = 'LEGACY_UNCLASSIFIED'
WHERE document_type NOT IN ('STUDENT_CARD', 'INTERNSHIP_CONTRACT', 'EMPLOYMENT_PROOF');

ALTER TABLE verification_documents ADD CONSTRAINT fk_verification_documents_reviewer
    FOREIGN KEY (reviewed_by) REFERENCES users (id);
ALTER TABLE verification_documents ADD CONSTRAINT uq_verification_documents_pending_slot
    UNIQUE (user_id, pending_slot);
ALTER TABLE verification_documents ADD CONSTRAINT ck_verification_documents_type
    CHECK (document_type IN ('STUDENT_CARD', 'INTERNSHIP_CONTRACT', 'EMPLOYMENT_PROOF', 'LEGACY_UNCLASSIFIED'));
ALTER TABLE verification_documents ADD CONSTRAINT ck_verification_documents_content_type
    CHECK (content_type IS NULL OR (content_type IN ('image/jpeg', 'image/png') AND document_type <> 'LEGACY_UNCLASSIFIED'));
ALTER TABLE verification_documents ADD CONSTRAINT ck_verification_documents_self_review
    CHECK (reviewed_by IS NULL OR reviewed_by <> user_id);
ALTER TABLE verification_documents ADD CONSTRAINT ck_verification_documents_pending_slot
    CHECK ((status = 'PENDING' AND content_type IS NOT NULL AND pending_slot IS NOT NULL AND pending_slot = 1)
        OR ((status <> 'PENDING' OR content_type IS NULL) AND pending_slot IS NULL));
ALTER TABLE verification_documents ADD CONSTRAINT ck_verification_documents_audit
    CHECK (
        (status = 'PENDING' AND reviewed_by IS NULL AND rejection_reason IS NULL)
        OR (status = 'APPROVED' AND rejection_reason IS NULL AND (reviewed_by IS NOT NULL OR content_type IS NULL))
        OR (status = 'REJECTED' AND (
            (reviewed_by IS NOT NULL AND rejection_reason IS NOT NULL AND LENGTH(TRIM(rejection_reason)) >= 10)
            OR (content_type IS NULL AND reviewed_by IS NULL AND rejection_reason IS NULL)
        ))
    );

CREATE INDEX ix_verification_documents_status_type_submitted
    ON verification_documents (status, document_type, submitted_at DESC, id);
CREATE INDEX ix_verification_documents_submitted ON verification_documents (submitted_at DESC, id);
CREATE INDEX ix_verification_documents_reviewer ON verification_documents (reviewed_by);
