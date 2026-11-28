package ma.s7hab.backend.verification;

import java.time.LocalDateTime;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ma.s7hab.backend.user.User;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "verification_documents")
public class VerificationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "document_type", nullable = false, length = 64)
    private DocumentType documentType;

    @JsonIgnore
    @Column(name = "storage_key", nullable = false, length = 512)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private Status status;

    @CreationTimestamp
    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "content_type", length = 32, updatable = false)
    private String contentType;

    @Column(name = "pending_slot")
    private Integer pendingSlot;

    protected VerificationDocument() {
    }

    public VerificationDocument(User user, DocumentType documentType, String storageKey, String contentType) {
        this.user = user;
        this.documentType = documentType;
        this.storageKey = storageKey;
        this.status = Status.PENDING;
        this.contentType = contentType;
        this.pendingSlot = 1;
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public DocumentType getDocumentType() {
        return documentType;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public Status getStatus() {
        return status;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    User reviewer() {
        return reviewedBy;
    }

    String rejectionReason() {
        return rejectionReason;
    }

    String contentType() {
        return contentType;
    }

    void review(User reviewer, String rejectionReason, LocalDateTime reviewedAt) {
        this.reviewedBy = reviewer;
        this.reviewedAt = reviewedAt.isBefore(submittedAt) ? submittedAt : reviewedAt;
        this.rejectionReason = rejectionReason;
        this.status = rejectionReason == null ? Status.APPROVED : Status.REJECTED;
        this.pendingSlot = null;
    }

    public enum DocumentType {
        STUDENT_CARD, INTERNSHIP_CONTRACT, EMPLOYMENT_PROOF, LEGACY_UNCLASSIFIED
    }

    public enum Status {
        PENDING, APPROVED, REJECTED
    }
}
