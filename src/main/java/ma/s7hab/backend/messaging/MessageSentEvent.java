package ma.s7hab.backend.messaging;

import java.util.UUID;

public record MessageSentEvent(UUID conversationId, UUID recipientId) {
}
