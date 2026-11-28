package ma.s7hab.backend.auth;

import java.time.Clock;
import java.time.Duration;

import ma.s7hab.backend.user.RoleRepository;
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
}
