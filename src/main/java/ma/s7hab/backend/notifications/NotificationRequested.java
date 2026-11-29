package ma.s7hab.backend.notifications;

import java.util.UUID;

/** Internal event published inside a business transaction. */
public record NotificationRequested(UUID recipientId, NotificationType type, String title, String message, String targetUrl) {
}
