package ma.s7hab.backend.review;

import java.time.LocalDateTime;
import java.util.UUID;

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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "review_reports")
class ReviewReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "review_id", nullable = false, updatable = false)
    private Review review;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporting_user_id", nullable = false, updatable = false)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reason", nullable = false, length = 24)
    private Reason reason;

    @Column(name = "details", length = 1000)
    private String details;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private Status status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolution_id", updatable = true)
    private ReviewModerationAction resolution;

    protected ReviewReport() {
    }

    ReviewReport(Review review, User reporter, Reason reason, String details, LocalDateTime now) {
        this.review = review;
        this.reporter = reporter;
        this.reason = reason;
        this.details = details;
        this.createdAt = now;
        this.status = Status.OPEN;
    }

    UUID id() { return id; }
    UUID reviewId() { return review.id(); }
    UUID reportingUserId() { return reporter.getId(); }
    Reason reason() { return reason; }
    String details() { return details; }
    LocalDateTime createdAt() { return createdAt; }
    Status status() { return status; }
    UUID resolutionId() { return resolution == null ? null : resolution.id(); }

    enum Status {
        OPEN, RESOLVED
    }

    enum Reason {
        HARASSMENT, SPAM, FALSE_INFORMATION, OTHER
    }
}
