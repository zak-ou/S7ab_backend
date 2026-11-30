package ma.s7hab.backend.listing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
        var service = new ListingService(users, listings, images, storage, decoder, 10, mock(ApplicationEventPublisher.class));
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

    @Test
    void createsADraftWithNormalizedFieldsAndUpdatesItAsOwner() {
        var users = mock(UserRepository.class);
        var listings = mock(ListingRepository.class);
        var images = mock(ListingImageRepository.class);
        var service = new ListingService(users, listings, images, mock(ListingImageStorage.class),
                mock(ListingImageDecoder.class), 10, mock(ApplicationEventPublisher.class));
        var actor = UUID.randomUUID();
        var id = UUID.randomUUID();
        var user = mock(User.class);
        when(user.getId()).thenReturn(actor);
        when(user.getStatus()).thenReturn(User.Status.ACTIVE);
        when(users.findById(actor)).thenReturn(Optional.of(user));
        when(listings.saveAndFlush(any(Listing.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var jwt = Jwt.withTokenValue("test").header("alg", "HS256").subject(actor.toString()).build();

        var draft = service.create(jwt, request("  Chambre initiale ", "1200.00"));

        assertEquals(Listing.Status.DRAFT, draft.status());
        assertEquals(actor, draft.ownerId());
        assertEquals("Chambre initiale", draft.title());
        assertEquals("Rabat", draft.city());
        assertEquals(List.of(), draft.images());
        var listing = new Listing(user, draft.title(), draft.description(), draft.listingType(), draft.city(),
                draft.neighborhood(), draft.monthlyBudget(), draft.genderPreference(), null, false, draft.availableFrom());
        when(listings.findOwnedForUpdate(id, actor)).thenReturn(Optional.of(listing));

        var updated = service.update(jwt, id, request("  Chambre rénovée ", "1300.00"));

        assertEquals("Chambre rénovée", updated.title());
        assertEquals(new BigDecimal("1300.00"), listing.getMonthlyBudget());
        assertEquals(Listing.Status.DRAFT, updated.status());
        verify(listings).flush();
    }

    @Test
    void deletingAnUnknownListingDoesNotTouchImagesOrStorage() {
        var users = mock(UserRepository.class);
        var listings = mock(ListingRepository.class);
        var images = mock(ListingImageRepository.class);
        var storage = mock(ListingImageStorage.class);
        var service = new ListingService(users, listings, images, storage, mock(ListingImageDecoder.class), 10, mock(ApplicationEventPublisher.class));
        var actor = UUID.randomUUID();
        var id = UUID.randomUUID();
        var user = mock(User.class);
        when(user.getId()).thenReturn(actor);
        when(user.getStatus()).thenReturn(User.Status.ACTIVE);
        when(users.findById(actor)).thenReturn(Optional.of(user));
        when(listings.findOwnedForUpdate(id, actor)).thenReturn(Optional.empty());
        var jwt = Jwt.withTokenValue("test").header("alg", "HS256").subject(actor.toString()).build();

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.delete(jwt, id)).getStatusCode());
        verifyNoInteractions(images, storage);
    }

    private static ListingDtos.WriteRequest request(String title, String budget) {
        return new ListingDtos.WriteRequest(title, "  Description ", "OFFER", " Rabat ", " Agdal ",
                new BigDecimal(budget), "ANY", null, null, false, LocalDate.of(2027, 1, 1));
    }
}
