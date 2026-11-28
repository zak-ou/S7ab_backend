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
@Table(name = "reviews")
class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experience_id", nullable = false, updatable = false)
    private RoommateExperience experience;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false, updatable = false)
    private User reviewer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewed_user_id", nullable = false, updatable = false)
    private User reviewedUser;

    @Column(name = "rating", nullable = false)
    private int rating;

    @Column(name = "comment", length = 2000)
    private String comment;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Review() {
    }

    Review(RoommateExperience experience, User reviewer, User target, int rating, String comment, LocalDateTime now) {
        this.experience = experience;
        this.reviewer = reviewer;
        this.reviewedUser = target;
        this.createdAt = now;
        edit(rating, comment, now);
    }

    void edit(int rating, String comment, LocalDateTime now) {
        this.rating = rating;
        this.comment = comment;
        this.status = Status.PENDING;
        this.updatedAt = now;
    }

    void moderate(Status decision, LocalDateTime now) {
        status = decision;
        updatedAt = now;
    }

    UUID id() { return id; }
    UUID experienceId() { return experience.id(); }
    UUID reviewerId() { return reviewer.getId(); }
    UUID reviewedUserId() { return reviewedUser.getId(); }
    int rating() { return rating; }
    String comment() { return comment; }
    Status status() { return status; }
    LocalDateTime createdAt() { return createdAt; }
    LocalDateTime updatedAt() { return updatedAt; }

    enum Status {
        PENDING, PUBLISHED, HIDDEN
    }
}
