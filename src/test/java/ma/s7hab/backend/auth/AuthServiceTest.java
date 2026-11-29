package ma.s7hab.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import ma.s7hab.backend.user.RoleRepository;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    @Test
    void aFailedPasswordCheckCannotIssueAnAccessOrRefreshToken() {
        var manager = mock(AuthenticationManager.class);
        var users = mock(UserRepository.class);
        var refreshTokens = mock(RefreshTokenRepository.class);
        var jwtEncoder = mock(JwtEncoder.class);
        var properties = new AuthProperties("s7hab-ma", "s7hab-api", Duration.ofMinutes(15), Duration.ofDays(30));
        var service = new AuthService(users, mock(RoleRepository.class), refreshTokens, mock(PasswordEncoder.class),
                manager, new LoginRateLimiter(), jwtEncoder, properties, Clock.systemUTC(),
                mock(PlatformTransactionManager.class));
        when(manager.authenticate(any(Authentication.class))).thenThrow(new BadCredentialsException("provider error"));

        var failure = assertThrows(ResponseStatusException.class, () -> service.login(
                new AuthDtos.LoginRequest("user@example.test", "incorrect-password"), "127.0.0.1"));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
        assertEquals("Invalid email or password.", failure.getReason());
        verifyNoInteractions(users, refreshTokens, jwtEncoder);
    }

    @Test
    void malformedRefreshTokenIsRejectedBeforeRepositoryAccess() {
        var tokens = mock(RefreshTokenRepository.class);
        var encoder = mock(JwtEncoder.class);
        var service = refreshService(tokens, encoder, Clock.systemUTC());

        var failure = assertThrows(ResponseStatusException.class, () -> service.refresh("not-a-refresh-token"));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
        verifyNoInteractions(tokens, encoder);
    }

    @Test
    void refreshAtExactExpirationDoesNotIssueReplacement() {
        var tokens = mock(RefreshTokenRepository.class);
        var encoder = mock(JwtEncoder.class);
        var now = Instant.parse("2027-01-15T12:00:00Z");
        var service = refreshService(tokens, encoder, Clock.fixed(now, java.time.ZoneOffset.UTC));
        var plaintext = "A".repeat(43);
        var hash = AuthService.tokenHash(plaintext);
        var original = new RefreshToken(mock(User.class), hash, now, now.minusSeconds(60));
        when(tokens.findByTokenHash(hash)).thenReturn(Optional.of(original));

        var failure = assertThrows(ResponseStatusException.class, () -> service.refresh(plaintext));

        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
        org.mockito.Mockito.verify(tokens).findByTokenHash(hash);
        org.mockito.Mockito.verifyNoMoreInteractions(tokens);
        verifyNoInteractions(encoder);
    }

    private static AuthService refreshService(RefreshTokenRepository tokens, JwtEncoder encoder, Clock clock) {
        return new AuthService(mock(UserRepository.class), mock(RoleRepository.class), tokens,
                mock(PasswordEncoder.class), mock(AuthenticationManager.class), new LoginRateLimiter(), encoder,
                new AuthProperties("s7hab-ma", "s7hab-api", Duration.ofMinutes(15), Duration.ofDays(30)),
                clock, mock(PlatformTransactionManager.class));
    }
}
