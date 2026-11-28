package ma.s7hab.backend.messaging;

import java.time.Instant;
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
import ma.s7hab.backend.user.User;

@Entity
@Table(name = "conversation_participants")
class ConversationParticipant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "participant_slot", nullable = false, updatable = false)
    private int participantSlot;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "last_read_at")
    private Instant lastReadAt;

    protected ConversationParticipant() {
    }

    ConversationParticipant(Conversation conversation, User user, int participantSlot) {
        this.conversation = conversation;
        this.user = user;
        this.participantSlot = participantSlot;
        this.joinedAt = conversation.updatedAt();
    }

    Instant markRead(Instant watermark) {
        if (lastReadAt == null || watermark.isAfter(lastReadAt)) {
            lastReadAt = watermark;
        }
        return lastReadAt;
    }
}
