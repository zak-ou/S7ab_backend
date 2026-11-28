package ma.s7hab.backend.matching;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Selection;
import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.profile.MatchingPreferences;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

@Repository
class MatchingListingRepository {

    private final EntityManager entityManager;
    private final MatchingWeights weights;

    MatchingListingRepository(EntityManager entityManager, MatchingWeights weights) {
        this.entityManager = entityManager;
        this.weights = weights;
    }

    Page<MatchCandidate> recommendations(UUID userId, MatchingPreferences preferences, Pageable page) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(MatchCandidate.class);
        var listing = query.from(Listing.class);
        Join<Listing, User> owner = listing.join("owner");
        query.select(projection(cb, listing, owner))
                .where(eligible(cb, listing, owner, userId, preferences))
                .orderBy(cb.desc(weightedUnits(cb, listing, preferences)), cb.desc(listing.get("createdAt")),
                        cb.asc(listing.get("id")));
        var candidates = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(page.getOffset()))
                .setMaxResults(page.getPageSize())
                .getResultList();
        return PageableExecutionUtils.getPage(candidates, page, () -> count(userId, preferences));
    }

    Optional<MatchCandidate> visibleListing(UUID listingId, UUID userId) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(MatchCandidate.class);
        var listing = query.from(Listing.class);
        Join<Listing, User> owner = listing.join("owner");
        query.select(projection(cb, listing, owner)).where(
                cb.equal(listing.get("id"), listingId),
                cb.equal(owner.get("status"), User.Status.ACTIVE),
                cb.or(cb.equal(listing.get("status"), Listing.Status.ACTIVE), cb.equal(owner.get("id"), userId)));
        return Optional.ofNullable(entityManager.createQuery(query).getSingleResultOrNull());
    }

    private long count(UUID userId, MatchingPreferences preferences) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var listing = query.from(Listing.class);
        Join<Listing, User> owner = listing.join("owner");
        query.select(cb.count(listing)).where(eligible(cb, listing, owner, userId, preferences));
        return entityManager.createQuery(query).getSingleResult();
    }

    private static Selection<MatchCandidate> projection(CriteriaBuilder cb, Root<Listing> listing, Join<Listing, User> owner) {
        return cb.construct(MatchCandidate.class, listing.get("id"), owner.get("id"), listing.get("title"),
                listing.get("type"), listing.get("city"), listing.get("neighborhood"), listing.get("monthlyBudget"),
                listing.get("availableFrom"), listing.get("lifestyle"), listing.get("status"));
    }

    private static Predicate eligible(CriteriaBuilder cb, Root<Listing> listing, Join<Listing, User> owner,
                                      UUID userId, MatchingPreferences preferences) {
        var conditions = new ArrayList<Predicate>();
        conditions.add(cb.equal(listing.get("status"), Listing.Status.ACTIVE));
        conditions.add(cb.equal(owner.get("status"), User.Status.ACTIVE));
        conditions.add(cb.notEqual(owner.get("id"), userId));
        conditions.add(cb.greaterThan(listing.<BigDecimal>get("monthlyBudget"), BigDecimal.ZERO));
        conditions.add(cb.lessThanOrEqualTo(listing.<BigDecimal>get("monthlyBudget"), preferences.budgetMax()));
        if (MatchingScoreCalculator.isSpecified(preferences.preferredCity())) {
            conditions.add(cb.equal(listing.get("city"), preferences.preferredCity()));
        }
        return cb.and(conditions);
    }

    // Only eligible rows reach this expression. Use the same half-point units as the Java calculator.
    private Expression<Integer> weightedUnits(CriteriaBuilder cb, Root<Listing> listing, MatchingPreferences preferences) {
        var budget = cb.<Integer>selectCase()
                .when(cb.lessThan(listing.<BigDecimal>get("monthlyBudget"), preferences.budgetMin()), weights.budget())
                .otherwise(2 * weights.budget());
        var availability = preferences.desiredMoveInDate() == null ? cb.literal(0) : points(cb,
                cb.lessThanOrEqualTo(listing.<LocalDate>get("availableFrom"), preferences.desiredMoveInDate()),
                weights.availability());
        var lifestyle = MatchingScoreCalculator.hasLifestylePreference(preferences) ? points(cb,
                cb.equal(listing.get("lifestyle"), Listing.Lifestyle.valueOf(preferences.lifestylePreference().name())),
                weights.lifestyle()) : cb.literal(0);
        var neighborhood = MatchingScoreCalculator.isSpecified(preferences.preferredNeighborhood()) ? points(cb,
                cb.equal(listing.get("neighborhood"), preferences.preferredNeighborhood()), weights.neighborhood())
                : cb.literal(0);
        return cb.sum(cb.sum(budget, availability), cb.sum(lifestyle, neighborhood));
    }

    private static Expression<Integer> points(CriteriaBuilder cb, Predicate condition, int weight) {
        return cb.<Integer>selectCase().when(condition, 2 * weight).otherwise(0);
    }
}
