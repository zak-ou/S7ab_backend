package ma.s7hab.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import ma.s7hab.backend.user.Role;
import ma.s7hab.backend.user.RoleRepository;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private static final Pattern REFRESH_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final JwsHeader ACCESS_HEADER = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();

    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final LoginRateLimiter loginRateLimiter;
    private final JwtEncoder jwtEncoder;
    private final AuthProperties properties;
    private final Clock clock;
    private final TransactionTemplate transactions;

    AuthService(UserRepository users, RoleRepository roles, RefreshTokenRepository refreshTokens,
                PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
                LoginRateLimiter loginRateLimiter, JwtEncoder jwtEncoder, AuthProperties properties,
                Clock clock, PlatformTransactionManager transactionManager) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.loginRateLimiter = loginRateLimiter;
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    void register(AuthDtos.RegistrationRequest request) {
        String email = User.normalizeEmail(request.email());
        String passwordHash = passwordEncoder.encode(request.password());
        try {
            transactions.executeWithoutResult(transaction -> {
                if (users.existsByEmail(email)) {
                    return;
                }
                var user = new User(request.firstName().strip(), request.lastName().strip(), email, passwordHash,
                        request.phoneNumber(), request.gender());
                user.addRole(roles.findByName("USER").orElseThrow(() -> new IllegalStateException("USER role missing.")));
                users.saveAndFlush(user);
            });
        } catch (DataIntegrityViolationException conflict) {
            // A competing transaction may have registered this email after the existence check.
            if (!users.existsByEmail(email)) {
                throw conflict;
            }
        }
    }

    public Session login(AuthDtos.LoginRequest request, String address) {
        String email = User.normalizeEmail(request.email());
        loginRateLimiter.checkAttempt(address, email);
        try {
            authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (BadCredentialsException invalid) {
            throw invalidCredentials();
        }
        return transactions.execute(transaction -> {
            User user = users.findByEmail(email).filter(candidate -> candidate.getStatus() == User.Status.ACTIVE)
                    .orElseThrow(AuthService::invalidCredentials);
            Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
            return issueSession(user, now, now.plus(properties.refreshTtl()).truncatedTo(ChronoUnit.MICROS));
        });
    }

    @Transactional
    public Session refresh(String plaintext) {
        if (!validRefreshFormat(plaintext)) {
            throw invalidRefreshToken();
        }
        RefreshToken current = refreshTokens.findByTokenHash(tokenHash(plaintext))
                .orElseThrow(AuthService::invalidRefreshToken);
        // Sample time after acquiring the row lock, so a blocked request cannot extend validity.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!current.isUsableAt(now) || current.user().getStatus() != User.Status.ACTIVE) {
            throw invalidRefreshToken();
        }
        current.revoke(now);
        return issueSession(current.user(), now, current.expiresAt());
    }

    @Transactional
    public void logout(String plaintext) {
        if (validRefreshFormat(plaintext)) {
            refreshTokens.findByTokenHash(tokenHash(plaintext)).ifPresent(token -> token.revoke(clock.instant()));
        }
    }

    private Session issueSession(User user, Instant now, Instant refreshExpiresAt) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String refresh = BASE64.encodeToString(bytes);
        refreshTokens.save(new RefreshToken(user, tokenHash(refresh), refreshExpiresAt, now));

        Instant issuedAt = now.truncatedTo(ChronoUnit.SECONDS);
        long lifetime = properties.accessTtl().toSeconds();
        var claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .audience(List.of(properties.audience()))
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(lifetime))
                .claim("roles", user.getRoles().stream().map(Role::getName).sorted().toList())
                .build();
        String access = jwtEncoder.encode(JwtEncoderParameters.from(ACCESS_HEADER, claims)).getTokenValue();
        return new Session(access, lifetime, refresh, refreshExpiresAt);
    }

    private static boolean validRefreshFormat(String plaintext) {
        return plaintext != null && REFRESH_FORMAT.matcher(plaintext).matches();
    }

    static String tokenHash(String plaintext) {
        try {
            return BASE64.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(plaintext.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private static ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
    }

    private static ResponseStatusException invalidRefreshToken() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token.");
    }

    record Session(String access, long accessExpiresIn, String refresh, Instant refreshExpiresAt) {

        @Override
        public String toString() {
            return "Session[redacted]";
        }
    }
}
