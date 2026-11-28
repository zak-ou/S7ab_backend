package ma.s7hab.backend.user.profile;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MatchingPreferences(BigDecimal budgetMin, BigDecimal budgetMax, String preferredCity,
                                  String preferredNeighborhood, LocalDate desiredMoveInDate,
                                  RoommatePreference.LifestylePreference lifestylePreference) {
}
