package ma.s7hab.backend.review;

import java.time.LocalDate;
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
import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.user.User;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "roommate_experiences")
class RoommateExperience {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "first_user_id", nullable = false, updatable = false)
    private User first;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "second_user_id", nullable = false, updatable = false)
    private User second;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "listing_id", updatable = false)
    private Listing listing;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false, updatable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private Status status;

    @Column(name = "first_confirmed_at")
    private LocalDateTime firstConfirmedAt;

    @Column(name = "second_confirmed_at")
    private LocalDateTime secondConfirmedAt;

    @Column(name = "first_completed_at")
    private LocalDateTime firstCompletedAt;

    @Column(name = "second_completed_at")
    private LocalDateTime secondCompletedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected RoommateExperience() {
    }

    RoommateExperience(User first, User second, UUID proposer, Listing listing, LocalDate startDate,
                       LocalDate endDate, LocalDateTime now) {
        this.first = first;
        this.second = second;
        this.listing = listing;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = Status.PENDING_CONFIRMATION;
        this.createdAt = now;
        this.updatedAt = now;
        confirm(proposer, now);
    }

    boolean confirm(UUID actor, LocalDateTime now) {
        if (status != Status.PENDING_CONFIRMATION && status != Status.CONFIRMED) {
            return false;
        }
        if (first.getId().equals(actor) && firstConfirmedAt == null) {
            firstConfirmedAt = now;
            updatedAt = now;
        } else if (second.getId().equals(actor) && secondConfirmedAt == null) {
            secondConfirmedAt = now;
            updatedAt = now;
        }
        if (firstConfirmedAt != null && secondConfirmedAt != null) {
            status = Status.CONFIRMED;
        }
        return true;
    }

    boolean complete(UUID actor, LocalDate today, LocalDateTime now) {
        if (status == Status.COMPLETED) {
            return true;
        }
        if (status != Status.CONFIRMED || today.isBefore(endDate)) {
            return false;
        }
        if (first.getId().equals(actor) && firstCompletedAt == null) {
            firstCompletedAt = now;
            updatedAt = now;
        } else if (second.getId().equals(actor) && secondCompletedAt == null) {
            secondCompletedAt = now;
            updatedAt = now;
        }
        if (firstCompletedAt != null && secondCompletedAt != null) {
            status = Status.COMPLETED;
        }
        return true;
    }

    boolean cancel(LocalDateTime now) {
        if (status == Status.COMPLETED) {
            return false;
        }
        if (status != Status.CANCELLED) {
            status = Status.CANCELLED;
            updatedAt = now;
        }
        return true;
    }

    boolean permitsReview(UUID actor, UUID target) {
        return status == Status.COMPLETED &&
                (first.getId().equals(actor) && second.getId().equals(target)
                 || second.getId().equals(actor) && first.getId().equals(target));
    }

    UUID id() { return id; }
    UUID firstUserId() { return first.getId(); }
    UUID secondUserId() { return second.getId(); }
    UUID listingId() { return listing == null ? null : listing.getId(); }
    LocalDate startDate() { return startDate; }
    LocalDate endDate() { return endDate; }
    Status status() { return status; }
    LocalDateTime firstConfirmedAt() { return firstConfirmedAt; }
    LocalDateTime secondConfirmedAt() { return secondConfirmedAt; }
    LocalDateTime firstCompletedAt() { return firstCompletedAt; }
    LocalDateTime secondCompletedAt() { return secondCompletedAt; }
    LocalDateTime createdAt() { return createdAt; }
    LocalDateTime updatedAt() { return updatedAt; }

    enum Status {
        PENDING_CONFIRMATION, CONFIRMED, COMPLETED, CANCELLED
    }
}
