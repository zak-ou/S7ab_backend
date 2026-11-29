package ma.s7hab.backend.listing;

import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListingFavoriteControllerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final ListingRepository listings = mock(ListingRepository.class);
    private final ListingFavoriteRepository favorites = mock(ListingFavoriteRepository.class);
    private final ListingFavoriteController controller = new ListingFavoriteController(favorites, listings, users, mock(ApplicationEventPublisher.class));
    private final UUID actor = UUID.randomUUID();
    private final Jwt principal = Jwt.withTokenValue("test").header("alg", "HS256").subject(actor.toString()).build();

    @Test
    void suspendedAccountCannotAddOrRemoveFavorites() {
        var user = mock(User.class);
        when(user.getStatus()).thenReturn(User.Status.SUSPENDED);
        when(users.findByIdForUpdate(actor)).thenReturn(Optional.of(user));
        var listing = UUID.randomUUID();

        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> controller.add(principal, listing)).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> controller.remove(principal, listing)).getStatusCode());
        verifyNoInteractions(favorites, listings);
    }

    @Test
    void repeatedAdditionDoesNotReadTheListingAgain() {
        var user = mock(User.class);
        when(user.getStatus()).thenReturn(User.Status.ACTIVE);
        when(users.findByIdForUpdate(actor)).thenReturn(Optional.of(user));
        var listing = UUID.randomUUID();
        when(favorites.existsByUserIdAndListingId(actor, listing)).thenReturn(true);

        assertEquals(HttpStatus.NO_CONTENT, controller.add(principal, listing).getStatusCode());
        verifyNoInteractions(listings);
    }
}
