package ma.s7hab.backend.user.profile;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProfileServiceTest {

    @Test
    void inactiveOwnerIsDeniedBeforeTheProfileOrPreferencesAreReadOrWritten() {
        UserRepository users = mock(UserRepository.class);
        UserProfileRepository profiles = mock(UserProfileRepository.class);
        RoommatePreferenceRepository preferences = mock(RoommatePreferenceRepository.class);
        ProfileService service = new ProfileService(users, profiles, preferences);
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "HS256").subject(id.toString())
                .issuedAt(now).expiresAt(now.plusSeconds(60)).build();
        User owner = mock(User.class);
        when(owner.getStatus()).thenReturn(User.Status.SUSPENDED);
        when(users.findByIdForUpdate(id)).thenReturn(Optional.of(owner));

        var payload = new ProfileDtos.PutProfileRequest(null, "Rabat", "STUDENT", null);
        var error = assertThrows(ResponseStatusException.class, () -> service.putProfile(jwt, payload));

        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatusCode());
        verifyNoInteractions(profiles, preferences);
    }
}
