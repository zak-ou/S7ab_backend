package ma.s7hab.backend.listing;

import java.util.ArrayList;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import ma.s7hab.backend.user.User;
import org.springframework.data.jpa.domain.Specification;

final class ListingSpecifications {

    private ListingSpecifications() {
    }

    static Specification<Listing> search(ListingDtos.SearchQuery search, Listing.Status status, UUID ownerId) {
        return (root, query, criteria) -> {
            var terms = new ArrayList<Predicate>();
            terms.add(criteria.equal(root.get("status"), status));
            terms.add(criteria.equal(root.get("owner").get("status"), User.Status.ACTIVE));
            if (ownerId != null) {
                terms.add(criteria.equal(root.get("owner").get("id"), ownerId));
            }
            if (search.city() != null) {
                terms.add(criteria.equal(root.get("city"), search.city().strip()));
            }
            if (search.neighborhood() != null) {
                terms.add(criteria.equal(root.get("neighborhood"), search.neighborhood().strip()));
            }
            if (search.listingType() != null) {
                terms.add(criteria.equal(root.get("type"), Listing.Type.valueOf(search.listingType())));
            }
            if (search.minBudget() != null) {
                terms.add(criteria.greaterThanOrEqualTo(root.get("monthlyBudget"), search.minBudget()));
            }
            if (search.maxBudget() != null) {
                terms.add(criteria.lessThanOrEqualTo(root.get("monthlyBudget"), search.maxBudget()));
            }
            if (search.availableFrom() != null) {
                terms.add(criteria.lessThanOrEqualTo(root.get("availableFrom"), search.availableFrom()));
            }
            return criteria.and(terms);
        };
    }
}
