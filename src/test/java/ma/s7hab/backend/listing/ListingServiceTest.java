package ma.s7hab.backend.listing;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListingServiceTest {

    @Test
    void aUserWhoDoesNotOwnAListingCannotDecodeOrStoreUploads() {
        var users = mock(UserRepository.class);
        var listings = mock(ListingRepository.class);
        var images = mock(ListingImageRepository.class);
        var storage = mock(ListingImageStorage.class);
        var decoder = mock(ListingImageDecoder.class);
        var service = new ListingService(users, listings, images, storage, decoder, 10);
        UUID actor = UUID.randomUUID();
        UUID listingId = UUID.randomUUID();
        var user = mock(User.class);
        when(user.getId()).thenReturn(actor);
        when(user.getStatus()).thenReturn(User.Status.ACTIVE);
        when(users.findById(actor)).thenReturn(Optional.of(user));
        when(listings.findOwnedForUpdate(listingId, actor)).thenReturn(Optional.empty());
        var now = Instant.now();
        var jwt = Jwt.withTokenValue("test").header("alg", "HS256").subject(actor.toString())
                .issuedAt(now).expiresAt(now.plusSeconds(60)).build();
        var upload = mock(MultipartFile.class);

        var error = assertThrows(ResponseStatusException.class, () -> service.uploadImage(jwt, listingId, upload));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(images, storage, decoder, upload);
    }
}
