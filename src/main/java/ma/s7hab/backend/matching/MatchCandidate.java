package ma.s7hab.backend.matching;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import ma.s7hab.backend.listing.Listing;

record MatchCandidate(UUID id, UUID ownerId, String title, Listing.Type listingType, String city, String neighborhood,
                      BigDecimal monthlyBudget, LocalDate availableFrom, Listing.Lifestyle lifestyle,
                      Listing.Status status) {
}
