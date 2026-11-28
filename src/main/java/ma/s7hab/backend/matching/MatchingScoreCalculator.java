package ma.s7hab.backend.matching;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.user.profile.MatchingPreferences;
import ma.s7hab.backend.user.profile.RoommatePreference.LifestylePreference;

final class MatchingScoreCalculator {

    private final MatchingWeights weights;

    MatchingScoreCalculator(MatchingWeights weights) {
        this.weights = weights;
    }

    Assessment assess(MatchingPreferences preferences, UUID userId, MatchCandidate candidate) {
        List<String> exclusions = exclusions(preferences, userId, candidate);
        if (!exclusions.isEmpty()) {
            return new Assessment(false, 0, List.of(), exclusions);
        }

        var criteria = List.of(budget(preferences, candidate), availability(preferences, candidate),
                lifestyle(preferences, candidate), neighborhood(preferences, candidate));
        int weightedUnits = criteria.stream().mapToInt(result -> result.outcome().units * result.weight()).sum();
        return new Assessment(true, weightedUnits / 2.0, criteria, criteria.stream().map(CriterionResult::reason).toList());
    }

    static boolean hasValidBudget(MatchingPreferences preferences) {
        return preferences.budgetMin() != null && preferences.budgetMax() != null
                && preferences.budgetMin().signum() >= 0
                && preferences.budgetMin().compareTo(preferences.budgetMax()) <= 0;
    }

    static boolean isSpecified(String text) {
        return text != null && !text.isBlank();
    }

    static boolean hasLifestylePreference(MatchingPreferences preferences) {
        return preferences.lifestylePreference() != null && preferences.lifestylePreference() != LifestylePreference.ANY;
    }

    private static List<String> exclusions(MatchingPreferences preferences, UUID userId, MatchCandidate candidate) {
        var reasons = new ArrayList<String>();
        if (candidate.status() != Listing.Status.ACTIVE) {
            reasons.add("The listing is not active.");
        }
        if (userId.equals(candidate.ownerId())) {
            reasons.add("The listing belongs to your account.");
        }
        if (isSpecified(preferences.preferredCity()) && !preferences.preferredCity().equals(candidate.city())) {
            reasons.add("The listing is outside your preferred city.");
        }
        BigDecimal price = candidate.monthlyBudget();
        if (!hasValidBudget(preferences) || price == null || price.signum() <= 0) {
            reasons.add("The listing or preference budget is invalid.");
        } else if (price.compareTo(preferences.budgetMax()) > 0) {
            reasons.add("The listing exceeds your maximum budget.");
        }
        return List.copyOf(reasons);
    }

    private CriterionResult budget(MatchingPreferences preferences, MatchCandidate candidate) {
        if (candidate.monthlyBudget().compareTo(preferences.budgetMin()) < 0) {
            return result(Criterion.BUDGET, weights.budget(), Outcome.PARTIAL,
                    "The price is below the minimum of your preferred budget range.");
        }
        return result(Criterion.BUDGET, weights.budget(), Outcome.MATCH,
                "The price is within your preferred budget range.");
    }

    private CriterionResult availability(MatchingPreferences preferences, MatchCandidate candidate) {
        if (preferences.desiredMoveInDate() == null || candidate.availableFrom() == null) {
            return result(Criterion.AVAILABILITY, weights.availability(), Outcome.MISSING,
                    "Availability could not be compared because a date is missing.");
        }
        if (candidate.availableFrom().isAfter(preferences.desiredMoveInDate())) {
            return result(Criterion.AVAILABILITY, weights.availability(), Outcome.NO_MATCH,
                    "The listing becomes available after your desired move-in date.");
        }
        return result(Criterion.AVAILABILITY, weights.availability(), Outcome.MATCH,
                "The listing is available by your desired move-in date.");
    }

    private CriterionResult lifestyle(MatchingPreferences preferences, MatchCandidate candidate) {
        if (!hasLifestylePreference(preferences) || candidate.lifestyle() == null) {
            return result(Criterion.LIFESTYLE, weights.lifestyle(), Outcome.MISSING,
                    "There is no specific lifestyle on both sides to compare.");
        }
        if (!preferences.lifestylePreference().name().equals(candidate.lifestyle().name())) {
            return result(Criterion.LIFESTYLE, weights.lifestyle(), Outcome.NO_MATCH,
                    "The listing lifestyle differs from your preference.");
        }
        return result(Criterion.LIFESTYLE, weights.lifestyle(), Outcome.MATCH,
                "The listing lifestyle matches your preference.");
    }

    private CriterionResult neighborhood(MatchingPreferences preferences, MatchCandidate candidate) {
        if (!isSpecified(preferences.preferredNeighborhood()) || !isSpecified(candidate.neighborhood())) {
            return result(Criterion.NEIGHBORHOOD, weights.neighborhood(), Outcome.MISSING,
                    "There is no specific neighborhood on both sides to compare.");
        }
        if (!preferences.preferredNeighborhood().equals(candidate.neighborhood())) {
            return result(Criterion.NEIGHBORHOOD, weights.neighborhood(), Outcome.NO_MATCH,
                    "The listing is in a different neighborhood.");
        }
        return result(Criterion.NEIGHBORHOOD, weights.neighborhood(), Outcome.MATCH,
                "The listing is in your preferred neighborhood.");
    }

    private static CriterionResult result(Criterion criterion, int weight, Outcome outcome, String reason) {
        return new CriterionResult(criterion, weight, outcome.units / 2.0, outcome, reason);
    }

    enum Criterion {
        BUDGET, AVAILABILITY, LIFESTYLE, NEIGHBORHOOD
    }

    enum Outcome {
        MATCH(2), PARTIAL(1), NO_MATCH(0), MISSING(0);

        final int units;

        Outcome(int units) {
            this.units = units;
        }
    }

    record CriterionResult(Criterion criterion, int weight, double score, Outcome outcome, String reason) {
    }

    record Assessment(boolean eligible, double score, List<CriterionResult> criteria, List<String> reasons) {
    }
}
