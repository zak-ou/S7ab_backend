package ma.s7hab.backend.review;

import java.util.UUID;

public record ReviewApprovedEvent(UUID reviewedUserId) {
}
