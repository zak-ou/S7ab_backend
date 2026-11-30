package ma.s7hab.backend.listing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PublishedListingAccess {
    private final ListingRepository listings;

    PublishedListingAccess(ListingRepository listings) {
        this.listings = listings;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Criteria> lockActive(UUID id) {
        return listings.findByIdForUpdate(id)
                .filter(listing -> listing.getStatus() == Listing.Status.ACTIVE
                        && listing.getOwner().getStatus() == User.Status.ACTIVE)
                .map(listing -> new Criteria(listing.getOwner().getId(), listing.getCity(), listing.getMonthlyBudget(),
                        listing.getType(), listing.getAvailableFrom()));
    }

    public record Criteria(UUID ownerId, String city, BigDecimal budget, Listing.Type type, LocalDate availableFrom) { }
}
