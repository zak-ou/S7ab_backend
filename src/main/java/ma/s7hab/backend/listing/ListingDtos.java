package ma.s7hab.backend.listing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

final class ListingDtos {

    private static final String TYPES = "OFFER|LOOKING_FOR_ROOMMATE";
    private static final String DISTRICT = "\\p{L}[\\p{L}\\p{M}\\p{N} .'’-]*";
    private static final String SORT = "(createdAt|monthlyBudget|availableFrom|title),(asc|desc)";

    private ListingDtos() {
    }

    record WriteRequest(@NotBlank @Size(max = 160) String title,
                        @NotBlank @Size(max = 4000) String description,
                        @NotNull @Pattern(regexp = TYPES) String listingType,
                        @NotNull @Size(max = 100) @Pattern(regexp = DISTRICT) String city,
                        @Size(max = 120) @Pattern(regexp = DISTRICT) String neighborhood,
                        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal monthlyBudget,
                        @NotNull @Pattern(regexp = "ANY|WOMAN|MAN|NON_BINARY|OTHER") String genderPreference,
                        @Size(max = 2000) String lifestylePreferences,
                        @Pattern(regexp = "QUIET|SOCIAL") String lifestyle,
                        Boolean petsAllowed,
                        @NotNull LocalDate availableFrom) {

        @JsonAnySetter
        void rejectUnknownProperty(String field, Object value) {
            throw new IllegalArgumentException("Unknown listing field.");
        }
    }

    record StatusRequest(@NotNull @Pattern(regexp = "DRAFT|ACTIVE|PAUSED|CLOSED") String status) {

        @JsonAnySetter
        void rejectUnknownProperty(String field, Object value) {
            throw new IllegalArgumentException("Unknown listing status field.");
        }
    }

    record PageQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size,
                     @Pattern(regexp = SORT) String sort) {
    }

    record SearchQuery(@Size(max = 100) @Pattern(regexp = DISTRICT) String city,
                       @Size(max = 120) @Pattern(regexp = DISTRICT) String neighborhood,
                       @Pattern(regexp = TYPES) String listingType,
                       @Pattern(regexp = "DRAFT|ACTIVE|PAUSED|CLOSED") String status,
                       @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal minBudget,
                       @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal maxBudget,
                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate availableFrom,
                       @Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size,
                       @Pattern(regexp = SORT) String sort) {

        @AssertTrue(message = "minBudget must be less than or equal to maxBudget")
        @JsonIgnore
        public boolean isBudgetRangeValid() {
            return minBudget == null || maxBudget == null || minBudget.compareTo(maxBudget) <= 0;
        }

        PageQuery pagination() {
            return new PageQuery(page, size, sort);
        }
    }

    record ListingResponse(UUID id, UUID ownerId, String title, String description, Listing.Type listingType,
                           String city, String neighborhood, BigDecimal monthlyBudget,
                           Listing.GenderPreference genderPreference, String lifestylePreferences,
                           Listing.Lifestyle lifestyle, boolean petsAllowed, LocalDate availableFrom, Listing.Status status,
                           LocalDateTime createdAt, LocalDateTime updatedAt, List<ImageResponse> images) {
    }

    record ImageResponse(UUID id, int displayOrder, LocalDateTime createdAt, String url) {
    }

    record ListingPage(List<ListingResponse> items, int page, int size, long totalElements, int totalPages) {
    }
}
