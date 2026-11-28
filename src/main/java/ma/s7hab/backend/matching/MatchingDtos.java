package ma.s7hab.backend.matching;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.matching.MatchingScoreCalculator.Assessment;
import ma.s7hab.backend.matching.MatchingScoreCalculator.CriterionResult;
import ma.s7hab.backend.matching.MatchingScoreCalculator.Outcome;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

final class MatchingDtos {

    private MatchingDtos() {
    }

    record PageQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size) {

        PageRequest pageable() {
            return PageRequest.of(page == null ? 0 : page, size == null ? 20 : size);
        }
    }

    record ListingSummary(UUID id, String title, Listing.Type listingType, String city, String neighborhood,
                          BigDecimal monthlyBudget, LocalDate availableFrom, Listing.Lifestyle lifestyle,
                          Listing.Status status) {

        static ListingSummary from(MatchCandidate candidate) {
            return new ListingSummary(candidate.id(), candidate.title(), candidate.listingType(), candidate.city(),
                    candidate.neighborhood(), candidate.monthlyBudget(), candidate.availableFrom(), candidate.lifestyle(),
                    candidate.status());
        }
    }

    record Result(ListingSummary listing, boolean eligible, double score,
                  List<CriterionResult> matchedCriteria, List<CriterionResult> unmatchedCriteria, List<String> reasons) {

        static Result from(MatchCandidate candidate, Assessment assessment) {
            return new Result(ListingSummary.from(candidate), assessment.eligible(), assessment.score(),
                    assessment.criteria().stream().filter(criterion -> criterion.outcome() == Outcome.MATCH).toList(),
                    assessment.criteria().stream().filter(criterion -> criterion.outcome() != Outcome.MATCH).toList(),
                    assessment.reasons());
        }
    }

    record RecommendationPage(List<Result> items, int page, int size, long totalElements, int totalPages) {

        static RecommendationPage from(Page<Result> results) {
            return new RecommendationPage(results.getContent(), results.getNumber(), results.getSize(),
                    results.getTotalElements(), results.getTotalPages());
        }
    }
}
