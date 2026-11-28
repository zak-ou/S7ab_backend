package ma.s7hab.backend.auth;

import java.time.Clock;
import java.time.Duration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.AUTH)
class AuthController {

    private static final String REFRESH_COOKIE = "__Host-s7hab-refresh";

    private final AuthService auth;
    private final Clock clock;

    AuthController(AuthService auth, Clock clock) {
        this.auth = auth;
        this.clock = clock;
    }

    @GetMapping("/csrf")
    ResponseEntity<AuthDtos.CsrfResponse> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new AuthDtos.CsrfResponse(token.getHeaderName(), token.getToken()));
    }

    @PostMapping("/register")
    ResponseEntity<Void> register(@Valid @RequestBody AuthDtos.RegistrationRequest request) {
        auth.register(request);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping("/login")
    ResponseEntity<AuthDtos.AccessTokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request,
                                                        HttpServletRequest httpRequest) {
        return sessionResponse(auth.login(request, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    ResponseEntity<AuthDtos.AccessTokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        return sessionResponse(auth.refresh(token));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO)).build();
    }

    private ResponseEntity<AuthDtos.AccessTokenResponse> sessionResponse(AuthService.Session session) {
        Duration remaining = Duration.between(clock.instant(), session.refreshExpiresAt());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, refreshCookie(session.refresh(), remaining.isNegative() ? Duration.ZERO : remaining))
                .body(new AuthDtos.AccessTokenResponse(session.access(), "Bearer", session.accessExpiresIn()));
    }

    private static String refreshCookie(String token, Duration lifetime) {
        return ResponseCookie.from(REFRESH_COOKIE, token).path("/").httpOnly(true)
                .secure(true).sameSite("Strict").maxAge(lifetime).build().toString();
    }
}
