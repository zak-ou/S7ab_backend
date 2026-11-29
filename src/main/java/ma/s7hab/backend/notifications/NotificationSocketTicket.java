package ma.s7hab.backend.notifications;

import java.time.Clock;
import java.time.Instant;

import ma.s7hab.backend.auth.AuthProperties;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class NotificationSocketTicket {
    static final String PURPOSE_CLAIM = "s7hab_purpose";
    static final String PURPOSE = "notification_socket";

    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final UserRepository users;
    private final Clock clock;

    NotificationSocketTicket(JwtEncoder encoder, AuthProperties properties, UserRepository users, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.users = users;
        this.clock = clock;
    }

    @PostMapping("/api/v1/notifications/socket-ticket")
    ResponseEntity<Ticket> issue(@AuthenticationPrincipal Jwt jwt) {
        if (!users.existsByIdAndStatus(UUID.fromString(jwt.getSubject()), User.Status.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Instant now = clock.instant();
        Instant expires = now.plusSeconds(120);
        var claims = JwtClaimsSet.builder().subject(jwt.getSubject()).issuer(properties.issuer())
                .audience(java.util.List.of(properties.audience())).issuedAt(now).expiresAt(expires)
                .claim(PURPOSE_CLAIM, PURPOSE).build();
        var token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Ticket(token.getTokenValue(), expires));
    }

    record Ticket(String token, Instant expiresAt) { }
}
