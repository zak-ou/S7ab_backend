package ma.s7hab.backend.messaging;

import java.time.Instant;
import java.util.UUID;

import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.user.User;

record ConversationSummary(UUID id, Instant createdAt, Instant updatedAt, Instant lastReadAt,
                           UUID listingId, String listingTitle, Listing.Status listingStatus,
                           UUID listingOwnerId, User.Status listingOwnerStatus,
                           UUID otherUserId, String otherFirstName,
                           UUID latestId, String latestContent, Instant latestCreatedAt, Instant latestDeletedAt,
                           Long unreadCount) {
}
