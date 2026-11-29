package ma.s7hab.backend.verification;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import ma.s7hab.backend.common.storage.BinaryStorage;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VerificationServiceTest {

    @Test
    void aStaleAdminTokenCannotReadStorageAfterTheDatabaseRoleHasBeenRevoked() {
        var users = mock(UserRepository.class);
        var repository = mock(VerificationRepository.class);
        var storage = mock(BinaryStorage.class);
        var service = new VerificationService(users, repository, storage, mock(VerificationFileValidator.class), mock(ApplicationEventPublisher.class));
        UUID userId = UUID.randomUUID();
        var account = mock(User.class);
        when(account.getStatus()).thenReturn(User.Status.ACTIVE);
        when(account.getRoles()).thenReturn(Set.of());
        when(users.findWithRolesById(userId)).thenReturn(Optional.of(account));
        Jwt principal = Jwt.withTokenValue("token").header("alg", "HS256").subject(userId.toString())
                .claim("roles", java.util.List.of("ADMIN")).build();

        var error = assertThrows(ResponseStatusException.class, () -> service.download(principal, UUID.randomUUID()));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(repository, storage);
    }

    @Test
    void inactiveAccountCannotExposeAnApprovedVerificationBadge() {
        var users = mock(UserRepository.class);
        var documents = mock(VerificationRepository.class);
        var service = new VerificationService(users, documents, mock(BinaryStorage.class), mock(VerificationFileValidator.class), mock(ApplicationEventPublisher.class));
        var id = UUID.randomUUID();

        assertFalse(service.isVerified(id));
        verifyNoInteractions(documents);
    }
}
