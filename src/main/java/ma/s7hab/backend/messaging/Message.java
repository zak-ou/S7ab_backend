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
import ma.s7hab.backend.user.User;

@Entity
@Table(name = "messages")
class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false, updatable = false)
    private User sender;

    @Column(length = 4000)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Message() {
    }

    Message(Conversation conversation, User sender, String content, Instant timestamp) {
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
        this.createdAt = timestamp;
        this.updatedAt = timestamp;
    }

    UUID id() {
        return id;
    }

    UUID conversationId() {
        return conversation.id();
    }

    UUID senderId() {
        return sender.getId();
    }

    String content() {
        return deletedAt == null ? content : null;
    }

    Instant createdAt() {
        return createdAt;
    }

    Instant updatedAt() {
        return updatedAt;
    }

    Instant deletedAt() {
        return deletedAt;
    }

    void edit(String replacement, Instant now) {
        content = replacement;
        updatedAt = editTime(now);
    }

    void delete(Instant now) {
        if (deletedAt == null) {
            updatedAt = editTime(now);
            deletedAt = updatedAt;
            content = null;
        }
    }

    private Instant editTime(Instant now) {
        Instant timestamp = now.truncatedTo(ChronoUnit.MICROS);
        return timestamp.isAfter(updatedAt) ? timestamp : updatedAt;
    }
}
