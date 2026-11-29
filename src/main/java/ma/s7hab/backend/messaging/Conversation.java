package ma.s7hab.backend.messaging;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ma.s7hab.backend.listing.Listing;

@Entity
@Table(name = "conversations")
class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false, updatable = false)
    private Listing listing;

    @Column(name = "first_user_id", nullable = false, updatable = false)
    private UUID firstUserId;

    @Column(name = "second_user_id", nullable = false, updatable = false)
    private UUID secondUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Conversation() {
    }

    Conversation(Listing listing, ParticipantPair pair, Instant createdAt) {
        this.listing = listing;
        this.firstUserId = pair.first();
        this.secondUserId = pair.second();
        this.createdAt = createdAt.truncatedTo(ChronoUnit.MICROS);
        this.updatedAt = this.createdAt;
    }

    UUID id() {
        return id;
    }

    UUID otherParticipant(UUID participant) {
        return firstUserId.equals(participant) ? secondUserId : firstUserId;
    }

    Instant updatedAt() {
        return updatedAt;
    }

    Instant recordMessage(Instant now) {
        Instant timestamp = now.truncatedTo(ChronoUnit.MICROS);
        updatedAt = timestamp.isAfter(updatedAt) ? timestamp : updatedAt.plus(1, ChronoUnit.MICROS);
        return updatedAt;
    }

    record ParticipantPair(UUID first, UUID second) {

        static ParticipantPair of(UUID actor, UUID recipient) {
            int order = actor.toString().compareTo(recipient.toString());
            if (order == 0) {
                throw new IllegalArgumentException("A conversation needs two distinct participants.");
            }
            return order < 0 ? new ParticipantPair(actor, recipient) : new ParticipantPair(recipient, actor);
        }
    }
}
