package ma.s7hab.backend.matching;

import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import ma.s7hab.backend.user.profile.MatchingPreferenceReader;
import ma.s7hab.backend.user.profile.MatchingPreferences;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class MatchingService {

    private final UserRepository users;
    private final MatchingPreferenceReader preferences;
    private final MatchingListingRepository listings;
    private final MatchingScoreCalculator calculator;

    MatchingService(UserRepository users, MatchingPreferenceReader preferences, MatchingListingRepository listings,
                    MatchingScoreCalculator calculator) {
        this.users = users;
        this.preferences = preferences;
        this.listings = listings;
        this.calculator = calculator;
    }

    public MatchingDtos.RecommendationPage recommendations(Jwt principal, MatchingDtos.PageQuery query) {
        UUID userId = activeUserId(principal);
        MatchingPreferences input = requirePreferences(userId);
        var page = query.pageable();
        if (!MatchingScoreCalculator.hasValidBudget(input) || input.budgetMax().signum() == 0) {
            return MatchingDtos.RecommendationPage.from(Page.empty(page));
        }

        return MatchingDtos.RecommendationPage.from(listings.recommendations(userId, input, page)
                .map(listing -> MatchingDtos.Result.from(listing, calculator.assess(input, userId, listing))));
    }

    public MatchingDtos.Result compatibility(Jwt principal, UUID listingId) {
        UUID userId = activeUserId(principal);
        MatchCandidate listing = listings.visibleListing(listingId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found."));
        return MatchingDtos.Result.from(listing, calculator.assess(requirePreferences(userId), userId, listing));
    }

    private UUID activeUserId(Jwt principal) {
        if (principal == null) {
            throw unauthorized();
        }
        UUID id = UUID.fromString(principal.getSubject());
        if (!users.existsByIdAndStatus(id, User.Status.ACTIVE)) {
            throw unauthorized();
        }
        return id;
    }

    private MatchingPreferences requirePreferences(UUID userId) {
        return preferences.findByUserId(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Create roommate preferences to use matching."));
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }
}
