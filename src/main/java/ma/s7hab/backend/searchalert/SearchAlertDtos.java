package ma.s7hab.backend.searchalert;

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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.s7hab.backend.listing.Listing;

final class SearchAlertDtos {
    private SearchAlertDtos() { }

    record Write(@NotBlank @Size(max = 120) String name,
                 @Size(max = 100) @Pattern(regexp = "\\p{L}[\\p{L}\\p{M}\\p{N} .'’-]*") String city,
                 @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal minBudget,
                 @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal maxBudget,
                 Listing.Type listingType, LocalDate moveInDate) {
        @AssertTrue(message = "minBudget must be less than or equal to maxBudget")
        @JsonIgnore
        public boolean isBudgetRangeValid() {
            return minBudget == null || maxBudget == null || minBudget.compareTo(maxBudget) <= 0;
        }

        @JsonAnySetter
        void rejectUnknownField(String field, Object ignored) {
            throw new IllegalArgumentException("Unknown search alert field.");
        }
    }

    record Status(@NotNull Boolean active) {
        @JsonAnySetter
        void rejectUnknownField(String field, Object ignored) {
            throw new IllegalArgumentException("Unknown search alert status field.");
        }
    }

    record Item(UUID id, String name, String city, BigDecimal minBudget, BigDecimal maxBudget,
                Listing.Type listingType, LocalDate moveInDate, boolean active, LocalDateTime createdAt,
                LocalDateTime updatedAt) { }
    record PageView(List<Item> items, int page, int size, long totalElements, int totalPages) { }
}
