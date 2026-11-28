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
@Table(name = "review_moderation_actions")
class ReviewModerationAction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "review_id", nullable = false, updatable = false)
    private Review review;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "administrator_id", nullable = false, updatable = false)
    private User administrator;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "previous_status", nullable = false, length = 24)
    private Review.Status previousStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "decision", nullable = false, length = 24)
    private Review.Status decision;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ReviewModerationAction() {
    }

    ReviewModerationAction(Review review, User administrator, Review.Status decision, String reason, LocalDateTime now) {
        this.review = review;
        this.administrator = administrator;
        this.previousStatus = review.status();
        this.decision = decision;
        this.reason = reason;
        this.createdAt = now;
    }

    UUID id() { return id; }
    UUID administratorId() { return administrator.getId(); }
    Review.Status previousStatus() { return previousStatus; }
    Review.Status decision() { return decision; }
    String reason() { return reason; }
    LocalDateTime createdAt() { return createdAt; }
}
