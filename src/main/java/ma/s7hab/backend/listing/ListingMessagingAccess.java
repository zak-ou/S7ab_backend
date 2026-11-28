package ma.s7hab.backend.listing;

import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import org.springframework.stereotype.Component;

@Component
public class ListingMessagingAccess {

    private final ListingRepository listings;

    ListingMessagingAccess(ListingRepository listings) {
        this.listings = listings;
    }

    public Optional<Listing> findActiveForUpdate(UUID id) {
        return listings.findByIdForUpdate(id).filter(listing -> listing.getStatus() == Listing.Status.ACTIVE
                && listing.getOwner().getStatus() == User.Status.ACTIVE);
    }
}
