package ma.s7hab.backend.messaging;

import java.util.UUID;

import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.user.User;

final class MessagingMapper {

    private static final int PREVIEW_LENGTH = 120;

    private MessagingMapper() {
    }

    static MessagingDtos.ConversationResponse conversation(ConversationSummary row, UUID viewerId) {
        boolean visible = row.listingOwnerStatus() == User.Status.ACTIVE
                && (row.listingStatus() == Listing.Status.ACTIVE || viewerId.equals(row.listingOwnerId()));
        var listing = new MessagingDtos.ListingSummary(row.listingId(),
                visible ? row.listingTitle() : null, visible ? row.listingStatus() : null, visible);
        var participant = new MessagingDtos.OtherParticipant(row.otherUserId(), row.otherFirstName());
        var lastMessage = row.latestId() == null ? null : new MessagingDtos.LastMessage(row.latestId(),
                row.latestDeletedAt() == null ? preview(row.latestContent()) : null,
                row.latestCreatedAt(), row.latestDeletedAt() != null);
        return new MessagingDtos.ConversationResponse(row.id(), listing, participant, row.createdAt(), row.updatedAt(),
                row.lastReadAt(), lastMessage, row.unreadCount());
    }

    static MessagingDtos.MessageResponse message(Message message) {
        return new MessagingDtos.MessageResponse(message.id(), message.conversationId(), message.senderId(),
                message.content(), message.createdAt(), message.updatedAt(), message.deletedAt());
    }

    private static String preview(String content) {
        if (content == null || content.codePointCount(0, content.length()) <= PREVIEW_LENGTH) {
            return content;
        }
        return content.substring(0, content.offsetByCodePoints(0, PREVIEW_LENGTH)) + "…";
    }
}
