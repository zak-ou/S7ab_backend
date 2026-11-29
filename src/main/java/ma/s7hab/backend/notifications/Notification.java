package ma.s7hab.backend.notifications;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.*;
import ma.s7hab.backend.user.User;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "notifications")
class Notification {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 32)
    private NotificationType type;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(nullable = false, length = 500)
    private String message;
    @Column(name = "is_read", nullable = false)
    private boolean read;
    @Column(nullable = false, length = 300)
    private String targetUrl;
    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected Notification() { }

    Notification(User recipient, NotificationRequested event, LocalDateTime createdAt) {
        id = UUID.randomUUID();
        this.recipient = recipient;
        type = event.type();
        title = event.title();
        message = event.message();
        targetUrl = event.targetUrl();
        this.createdAt = createdAt;
    }

    void markRead() { read = true; }

    NotificationDtos.Item view() {
        return new NotificationDtos.Item(id, type, title, message, read, targetUrl, createdAt);
    }
}
