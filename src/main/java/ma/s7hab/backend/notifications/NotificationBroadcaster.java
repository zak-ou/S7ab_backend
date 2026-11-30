package ma.s7hab.backend.notifications;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class NotificationBroadcaster {
    private static final Logger log = LoggerFactory.getLogger(NotificationBroadcaster.class);
    private final SimpMessagingTemplate messaging;

    NotificationBroadcaster(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    public void send(UUID recipient, UUID notification) {
        try {
            messaging.convertAndSendToUser(recipient.toString(), "/queue/notifications", notification.toString());
        } catch (RuntimeException failure) {
            log.error("Failed to deliver committed notification {}", notification, failure);
        }
    }
}
