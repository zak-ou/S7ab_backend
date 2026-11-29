package ma.s7hab.backend.notifications;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

final class NotificationDtos {
    private NotificationDtos() { }

    record Item(UUID id, NotificationType type, String title, String message, boolean read,
                String targetUrl, LocalDateTime createdAt) { }
    record PageView(List<Item> items, int page, int size, long totalElements, int totalPages) { }
    record UnreadCount(long count) { }
}
