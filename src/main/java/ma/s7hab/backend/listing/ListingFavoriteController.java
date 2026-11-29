package ma.s7hab.backend.listing;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import ma.s7hab.backend.common.util.ApiPaths;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(ApiPaths.MY_FAVORITES)
class ListingFavoriteController {
    private final ApplicationEventPublisher events;
    private final ListingFavoriteRepository favorites;
    private final ListingRepository listings;
    private final UserRepository users;

    ListingFavoriteController(ListingFavoriteRepository favorites, ListingRepository listings, UserRepository users, ApplicationEventPublisher events) {
        this.events = events;
        this.favorites = favorites;
        this.listings = listings;
        this.users = users;
    }

    @GetMapping
    @Transactional(readOnly = true)
    ResponseEntity<FavoritePage> mine(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var result = favorites.findByUserId(owner(principal, false), PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "savedAt").and(Sort.by("id"))));
        var items = result.getContent().stream().map(item -> new FavoriteItem(item.listingId(), item.title())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new FavoritePage(items, result.getTotalPages()));
    }

    @GetMapping("/status")
    @Transactional(readOnly = true)
    ResponseEntity<List<UUID>> status(@AuthenticationPrincipal Jwt principal, @RequestParam List<UUID> ids) {
        if (ids.size() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var selected = favorites.findByUserIdAndListingIdIn(owner(principal, false), ids).stream()
                .map(ListingFavorite::listingId).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(selected);
    }

    @PutMapping("/{id}")
    @Transactional
    ResponseEntity<Void> add(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        var userId = owner(principal, true);
        if (!favorites.existsByUserIdAndListingId(userId, id)) {
            var listing = listings.findById(id).filter(item -> item.getStatus() == Listing.Status.ACTIVE
                    && item.getOwner().getStatus() == User.Status.ACTIVE)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            favorites.save(new ListingFavorite(userId, id, listing.getTitle(), LocalDateTime.now(ZoneOffset.UTC)));
            UUID ownerId = listing.getOwner().getId();
            if (!userId.equals(ownerId)) {
                events.publishEvent(new ListingFavoritedEvent(id, ownerId));
            }
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @Transactional
    ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        favorites.deleteByUserIdAndListingId(owner(principal, true), id);
        return ResponseEntity.noContent().build();
    }

    private UUID owner(Jwt principal, boolean lock) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var id = UUID.fromString(principal.getSubject());
        var user = lock ? users.findByIdForUpdate(id) : users.findById(id);
        if (user.filter(item -> item.getStatus() == User.Status.ACTIVE).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return id;
    }

    record FavoriteItem(UUID listingId, String title) { }
    record FavoritePage(List<FavoriteItem> items, int totalPages) { }
}
