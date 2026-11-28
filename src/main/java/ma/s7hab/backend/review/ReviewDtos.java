package ma.s7hab.backend.review;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class ReviewDtos {

    private ReviewDtos() {
    }

    record ExperienceRequest(@NotNull UUID participantId, UUID listingId,
                             @NotNull LocalDate startDate, @NotNull LocalDate endDate) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown experience field.");
        }
    }

    record CreateReview(@NotNull UUID experienceId, @NotNull @Min(1) @Max(5) @Digits(integer = 1, fraction = 0) BigDecimal rating,
                        @Size(max = 2000) String comment) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown review field.");
        }
    }

    static final class EditReview {

        @Min(1)
        @Max(5)
        @Digits(integer = 1, fraction = 0)
        @JsonSetter(value = "rating", nulls = Nulls.FAIL)
        private BigDecimal rating;

        @Size(max = 2000)
        private String comment;
        private boolean commentProvided;

        @JsonSetter("comment")
        void setComment(String value) {
            comment = value;
            commentProvided = true;
        }

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown review field.");
        }

        BigDecimal rating() { return rating; }
        String comment() { return comment; }
        boolean commentProvided() { return commentProvided; }
    }

    record ReportRequest(@NotNull @Pattern(regexp = "HARASSMENT|SPAM|FALSE_INFORMATION|OTHER") String reason,
                         @Size(max = 1000) String details) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown report field.");
        }
    }

    record ModerateRequest(@NotNull @Pattern(regexp = "PUBLISHED|HIDDEN") String status,
                           @NotBlank @Size(max = 500) String reason) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown moderation field.");
        }
    }

    record PageQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size) {

        PageRequest pageable() {
            return PageRequest.of(page == null ? 0 : page, size == null ? 20 : size,
                    Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        }
    }

    record AdminReviewQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size,
                            @Pattern(regexp = "PENDING|PUBLISHED|HIDDEN") String status) {

        PageRequest pageable() {
            return new PageQuery(page, size).pageable();
        }
    }

    record AdminReportQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size,
                            @Pattern(regexp = "OPEN|RESOLVED") String status) {

        PageRequest pageable() {
            return new PageQuery(page, size).pageable();
        }
    }

    record PageView<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

        static <T> PageView<T> from(Page<T> page) {
            return new PageView<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }

    record ExperienceView(UUID id, UUID firstParticipantId, UUID secondParticipantId, UUID listingId,
                          LocalDate startDate, LocalDate endDate, RoommateExperience.Status status,
                          LocalDateTime firstConfirmedAt, LocalDateTime secondConfirmedAt,
                          LocalDateTime firstCompletedAt, LocalDateTime secondCompletedAt,
                          LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    record PublicReview(UUID id, int rating, String comment, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    record ReviewView(UUID id, UUID experienceId, UUID reviewerId, UUID reviewedUserId, int rating, String comment,
                      Review.Status status, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    record RatingSummary(BigDecimal averageRating, long totalPublishedReviews, Map<Integer, Long> distribution) {
    }

    record PublicReviews(PageView<PublicReview> reviews, RatingSummary summary) {
    }

    record ReportReceipt(UUID id, UUID reviewId, ReviewReport.Status status, LocalDateTime createdAt) {
    }

    record ReportView(UUID id, UUID reviewId, UUID reportingUserId, ReviewReport.Reason reason, String details,
                      ReviewReport.Status status, UUID resolutionId, LocalDateTime createdAt) {
    }

    record ModerationView(UUID id, UUID reviewId, UUID administratorId, Review.Status previousStatus,
                          Review.Status decision, String reason, LocalDateTime createdAt, int resolvedReports) {
    }
}
