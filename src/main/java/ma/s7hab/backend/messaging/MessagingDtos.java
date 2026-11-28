package ma.s7hab.backend.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.s7hab.backend.listing.Listing;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

final class MessagingDtos {

    private MessagingDtos() {
    }

    record StartConversation(@NotNull UUID listingId, UUID recipientId) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown conversation field.");
        }
    }

    record WriteMessage(@NotBlank @Size(max = 4000) String content) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown message field.");
        }
    }

    record PageQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size) {

        PageRequest pageable() {
            return PageRequest.of(page == null ? 0 : page, size == null ? 20 : size);
        }
    }

    record PageResult<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

        static <T> PageResult<T> from(Page<T> source) {
            return new PageResult<>(source.getContent(), source.getNumber(), source.getSize(),
                    source.getTotalElements(), source.getTotalPages());
        }
    }

    record OtherParticipant(UUID id, String firstName) {
    }

    record ListingSummary(UUID id, String title, Listing.Status status, boolean visible) {
    }

    record LastMessage(UUID id, String preview, Instant createdAt, boolean deleted) {
    }

    record ConversationResponse(UUID id, ListingSummary listing, OtherParticipant otherParticipant,
                                Instant createdAt, Instant updatedAt, Instant lastReadAt,
                                LastMessage lastMessage, long unreadCount) {
    }

    record MessageResponse(UUID id, UUID conversationId, UUID senderId, String content,
                           Instant createdAt, Instant updatedAt, Instant deletedAt) {
    }

    record ReadResponse(Instant lastReadAt) {
    }
}
