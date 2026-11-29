package ma.s7hab.backend.matching;


import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.matching.MatchingScoreCalculator.Outcome;
import ma.s7hab.backend.user.profile.MatchingPreferences;
import ma.s7hab.backend.user.profile.RoommatePreference.LifestylePreference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchingScoreCalculatorTest {

    private static final UUID SEEKER = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();
    private static final LocalDate MOVE_IN = LocalDate.of(2027, 1, 15);

    private final MatchingScoreCalculator calculator = new MatchingScoreCalculator(new MatchingWeights(40, 25, 20, 15));

    @Test
    void fullyMatchingCriteriaScoreOneHundredIncludingTheDateAndBudgetBoundaries() {
        var result = calculator.assess(preferences("1500", "2500"), SEEKER,
                candidate("2500", MOVE_IN, Listing.Lifestyle.QUIET, "Agdal"));
        assertTrue(result.eligible());
        assertEquals(100, result.score());
        assertTrue(result.criteria().stream().allMatch(criterion -> criterion.score() == 1));
    }

    @Test
    void scoresEachCriterionAndReturnsTheWeightedPercentageAndReasons() {
        var result = calculator.assess(preferences("1500", "2500"), SEEKER,
                candidate("1200", MOVE_IN.minusDays(1), Listing.Lifestyle.SOCIAL, "Hassan"));
        assertEquals(45, result.score());
        assertEquals(List.of(Outcome.PARTIAL, Outcome.MATCH, Outcome.NO_MATCH, Outcome.NO_MATCH),
                result.criteria().stream().map(MatchingScoreCalculator.CriterionResult::outcome).toList());
        assertEquals(List.of(0.5, 1.0, 0.0, 0.0),
                result.criteria().stream().map(MatchingScoreCalculator.CriterionResult::score).toList());
        assertTrue(result.reasons().stream().allMatch(reason -> !reason.isBlank()));
        var late = calculator.assess(preferences("1500", "2500"), SEEKER,
                candidate("2000", MOVE_IN.plusDays(1), Listing.Lifestyle.QUIET, "Agdal"));
        assertEquals(75, late.score());
    }

    @Test
    void optionalAndMissingDataReceiveNoPoints() {
        var unspecified = new MatchingPreferences(BigDecimal.ZERO, new BigDecimal("2500"), "Rabat",
                null, null, LifestylePreference.ANY);
        var result = calculator.assess(unspecified, SEEKER,
                candidate("1000", MOVE_IN, Listing.Lifestyle.QUIET, "Agdal"));
        assertEquals(40, result.score());
        assertEquals(List.of(Outcome.MATCH, Outcome.MISSING, Outcome.MISSING, Outcome.MISSING),
                result.criteria().stream().map(MatchingScoreCalculator.CriterionResult::outcome).toList());

        result = calculator.assess(preferences("1500", "2500"), SEEKER, candidate("2000", null, null, null));
        assertEquals(40, result.score());
    }

    @Test
    void mandatoryFiltersRejectInvalidBudgetOutsideCityInactiveAndOwnedListings() {
        var good = preferences("1500", "2500");
        var listing = candidate("2000", MOVE_IN, Listing.Lifestyle.QUIET, "Agdal");
        for (var invalid : List.of(preferences("0", "0"), preferences("2500", "1500"),
                preferences("-1", "2500"), new MatchingPreferences(null, null, "Rabat", null, null, null))) {
            var result = calculator.assess(invalid, SEEKER, listing);
            assertFalse(result.eligible());
            assertEquals(0, result.score());
        }
        for (String price : List.of("-1", "0", "2500.01")) {
            assertFalse(calculator.assess(good, SEEKER, candidate(price, MOVE_IN, Listing.Lifestyle.QUIET, "Agdal")).eligible());
        }
        var inaccessible = new MatchCandidate(listing.id(), SEEKER, "Room", Listing.Type.OFFER, "Salé", "Agdal",
                listing.monthlyBudget(), MOVE_IN, Listing.Lifestyle.QUIET, Listing.Status.DRAFT);
        var rejected = calculator.assess(good, SEEKER, inaccessible);
        assertFalse(rejected.eligible());
        assertEquals(3, rejected.reasons().size());
    }

    @Test
    void weightsMustTotalOneHundredAndScoresStayInRangeWithCustomWeights() {
        assertThrows(IllegalArgumentException.class, () -> new MatchingWeights(41, 25, 20, 15));
        assertThrows(IllegalArgumentException.class, () -> new MatchingWeights(-1, 51, 25, 25));
        var custom = new MatchingScoreCalculator(new MatchingWeights(33, 27, 25, 15));
        var range = preferences("2000", "2000");
        assertEquals(16.5, custom.assess(range, SEEKER, candidate("1500", null, null, null)).score());
        for (String price : List.of("0", "1", "1500", "2000", "2001")) {
            for (var date : List.of(MOVE_IN, MOVE_IN.plusDays(1))) {
                var result = custom.assess(range, SEEKER, candidate(price, date, Listing.Lifestyle.QUIET, "Agdal"));
                assertTrue(result.score() >= 0 && result.score() <= 100);
                assertTrue(result.criteria().stream().allMatch(c -> c.score() >= 0 && c.score() <= 1));
            }
        }
    }

    private static MatchingPreferences preferences(String min, String max) {
        return new MatchingPreferences(new BigDecimal(min), new BigDecimal(max), "Rabat", "Agdal",
                MOVE_IN, LifestylePreference.QUIET);
    }

    private static MatchCandidate candidate(String price, LocalDate date, Listing.Lifestyle lifestyle, String neighborhood) {
        return new MatchCandidate(UUID.randomUUID(), OWNER, "Room", Listing.Type.OFFER, "Rabat", neighborhood,
                new BigDecimal(price), date, lifestyle, Listing.Status.ACTIVE);
    }

    @Test
    void zeroWeightCriteriaStillExplainDifferencesWithoutReducingTheScore() {
        var budgetOnly = new MatchingScoreCalculator(new MatchingWeights(100, 0, 0, 0));
        var result = budgetOnly.assess(preferences("1500", "2500"), SEEKER,
                candidate("2500", MOVE_IN.plusDays(1), Listing.Lifestyle.SOCIAL, "Hassan"));

        assertTrue(result.eligible());
        assertEquals(100, result.score());
        assertEquals(List.of(Outcome.MATCH, Outcome.NO_MATCH, Outcome.NO_MATCH, Outcome.NO_MATCH),
                result.criteria().stream().map(MatchingScoreCalculator.CriterionResult::outcome).toList());
    }
}
