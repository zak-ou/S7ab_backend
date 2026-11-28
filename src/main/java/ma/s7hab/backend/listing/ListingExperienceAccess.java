package ma.s7hab.backend.listing;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

@Component
public class ListingExperienceAccess {

    private final ListingRepository listings;

    ListingExperienceAccess(ListingRepository listings) {
        this.listings = listings;
    }

    public Optional<Listing> findForProposal(UUID id, UUID proposer, UUID invitee) {
        return listings.findByIdForUpdate(id).filter(listing -> {
            UUID owner = listing.getOwner().getId();
            return proposer.equals(owner) || invitee.equals(owner) && listing.getStatus() == Listing.Status.ACTIVE;
        });
    }
}
