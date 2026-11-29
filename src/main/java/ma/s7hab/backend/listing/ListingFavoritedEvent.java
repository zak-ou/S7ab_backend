package ma.s7hab.backend.listing;

import java.util.UUID;

public record ListingFavoritedEvent(UUID listingId, UUID ownerId) {
}
