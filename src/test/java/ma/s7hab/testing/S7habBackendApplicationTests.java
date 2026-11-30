package ma.s7hab.testing;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.Cookie;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import ma.s7hab.backend.S7habBackendApplication;
import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.listing.ListingImage;
import ma.s7hab.backend.user.Role;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import ma.s7hab.backend.verification.VerificationDocument;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockCookie;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class S7habBackendApplicationTests {

    private static final String PASSWORD = "a-good-test-password";

    @TempDir
    static Path listingStorage;

    @TempDir
    static Path verificationStorage;

    private static ConfigurableApplicationContext context;
    private static MockMvc mvc;

    @BeforeAll
    static void startApplication() {
        // Spring's JUnit extension requires JUnit 6. Start the full context through Boot for JUnit 5.
        context = new SpringApplicationBuilder(S7habBackendApplication.class, TestController.class)
                .initializers(application -> TestPropertyValues.of(
                        "server.port=0",
                        "app.auth.jwt-secret=" + Base64.getEncoder()
                                .encodeToString(new SecureRandom().generateSeed(32)),
                        "spring.datasource.url=" + System.getenv().getOrDefault("S7HAB_TEST_DB_URL", "jdbc:h2:mem:s7hab"),
                        "spring.datasource.username=" + System.getenv().getOrDefault("S7HAB_TEST_DB_USER", "sa"),
                        "spring.datasource.password=" + System.getenv().getOrDefault("S7HAB_TEST_DB_PASSWORD", ""),
                        "app.listings.storage-root=" + listingStorage,
                        "app.listings.max-images=2",
                        "app.listings.image-max-size=1KB",
                        "app.verification.storage-root=" + verificationStorage,
                        "app.verification.document-max-size=1KB",
                        "app.cors.allowed-origins=http://localhost:3000"
                ).applyTo(application))
                .run();
        mvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) context)
                .apply(springSecurity())
                .build();
    }

    @AfterAll
    static void stopApplication() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void contextStarts() {
        assertTrue(context.isActive());
    }

    @Test
    void apiHealthIsPublic() throws Exception {
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("s7hab-backend"));
    }

    @Test
    void actuatorHealthAndProbesArePublic() throws Exception {
        for (String path : new String[] {"/health", "/health/liveness", "/health/readiness"}) {
            mvc.perform(get("/actuator" + path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components").doesNotExist());
        }
    }

    @Test
    void anonymousRequestsReceiveJsonWithABearerChallengeAndWithoutSession() throws Exception {
        mvc.perform(get("/api/v1/test-resource"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/v1/test-resource"))
                .andExpect(result -> assertNull(result.getRequest().getSession(false)));
    }

    @Test
    void authenticatedRequestsReachProtectedRoutes() throws Exception {
        mvc.perform(get("/api/v1/test-resource").with(user("test-user")))
                .andExpect(status().isOk());
    }

    @Test
    void invalidBodiesReturnFieldViolations() throws Exception {
        mvc.perform(post("/api/v1/test-resource")
                        .with(user("test-user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.violations[0].field").value("name"));
    }

    @Test
    void missingRoutesReturnTheApiErrorFormat() throws Exception {
        mvc.perform(get("/api/v1/missing").with(user("test-user")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/v1/missing"));
    }

    @Test
    void preflightAllowsTheConfiguredOriginWithoutAuthentication() throws Exception {
        mvc.perform(options("/api/v1/test-resource")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));
    }

    @Test
    void preflightRejectsUnconfiguredOrigins() throws Exception {
        mvc.perform(options("/api/v1/test-resource")
                        .header(HttpHeaders.ORIGIN, "https://other.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void flywayAppliedTheInitialSchema() {
        Flyway flyway = context.getBean(Flyway.class);
        Set<String> appliedVersions = Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getState() == MigrationState.SUCCESS)
                .map(migration -> migration.getVersion().getVersion())
                .collect(Collectors.toSet());
        assertTrue(appliedVersions.containsAll(Set.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11")));
    }

    @Test
    void allEntitiesAndRelationshipsRoundTrip() {
        inTransaction(entityManager -> {
            Role member = new Role("TEST_MEMBER");
            Role moderator = new Role("TEST_MODERATOR");
            User user = new User("Samira", "Amrani", "  SAMIRA@example.test ", "test-hash", null, User.Gender.WOMAN);
            entityManager.persist(member);
            entityManager.persist(moderator);
            user.addRole(member);
            user.addRole(moderator);
            entityManager.persist(user);

            Listing listing = new Listing(user, "Room in Rabat", "Near campus", Listing.Type.OFFER,
                    "Rabat", "Agdal", new BigDecimal("1750.50"), Listing.GenderPreference.ANY,
                    null, false, LocalDate.of(2027, 1, 15));
            entityManager.persist(listing);
            ListingImage image = new ListingImage(listing, "listings/room.webp", 0);
            entityManager.persist(image);
            VerificationDocument document = new VerificationDocument(user, VerificationDocument.DocumentType.STUDENT_CARD,
                    UUID.randomUUID() + ".png", "image/png");
            entityManager.persist(document);
            entityManager.flush();
            entityManager.clear();

            User savedUser = entityManager.find(User.class, user.getId());
            assertEquals("samira@example.test", savedUser.getEmail());
            assertEquals(Set.of("TEST_MEMBER", "TEST_MODERATOR"),
                    savedUser.getRoles().stream().map(Role::getName).collect(Collectors.toSet()));
            assertNotNull(savedUser.getCreatedAt());
            assertNotNull(savedUser.getUpdatedAt());
            Listing savedListing = entityManager.find(Listing.class, listing.getId());
            assertEquals(new BigDecimal("1750.50"), savedListing.getMonthlyBudget());
            assertEquals(LocalDate.of(2027, 1, 15), savedListing.getAvailableFrom());
            assertEquals(Listing.Status.DRAFT, savedListing.getStatus());
            assertEquals(user.getId(), savedListing.getOwner().getId());
            assertEquals(listing.getId(), entityManager.find(ListingImage.class, image.getId()).getListing().getId());
            VerificationDocument savedDocument = entityManager.find(VerificationDocument.class, document.getId());
            assertEquals(user.getId(), savedDocument.getUser().getId());
            assertEquals(VerificationDocument.Status.PENDING, savedDocument.getStatus());
            assertNull(savedDocument.getReviewedAt());
            JsonMapper mapper = context.getBean(JsonMapper.class);
            var userJson = mapper.valueToTree(savedUser);
            var documentJson = mapper.valueToTree(savedDocument);
            assertFalse(userJson.has("passwordHash"));
            assertFalse(userJson.has("roles"));
            assertFalse(documentJson.has("user"));
            assertFalse(documentJson.has("storageKey"));
        });
    }

    @Test
    void databaseRejectsDuplicateCanonicalEmail() {
        inTransaction(entityManager -> {
            entityManager.persist(new User("First", "Owner", "Same@Example.test", "test-hash", null, null));
            entityManager.flush();
            entityManager.persist(new User("Second", "Owner", " same@example.test ", "test-hash", null, null));
            var violation = assertThrows(ConstraintViolationException.class, entityManager::flush);
            assertEquals("23505", violation.getSQLState());
        });
    }

    @Test
    void databaseRejectsMissingOwners() {
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        UUID missing = UUID.randomUUID();
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO listings (id, owner_id, title, description, listing_type, city, monthly_budget,
                                      gender_preference, pets_allowed, available_from, status, created_at, updated_at)
                VALUES (?, ?, 'Room', 'Description', 'OFFER', 'Rabat', 1500, 'ANY', false,
                        CURRENT_DATE, 'DRAFT', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), missing));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO listing_images (id, listing_id, storage_key, display_order, created_at)
                VALUES (?, ?, 'missing.webp', 0, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), missing));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO verification_documents (id, user_id, document_type, storage_key, status, submitted_at)
                VALUES (?, ?, 'STUDENT_CARD', 'missing.webp', 'PENDING', CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), missing));
    }

    @Test
    void registrationValidatesAndStoresOnlyABcryptHashAndTheDefaultRole() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Leila","lastName":"Amrani","email":"bad","password":"short"}
                                """))
                .andExpect(status().isBadRequest());

        String email = uniqueEmail();
        register(email.toUpperCase(Locale.ROOT));
        User user = context.getBean(UserRepository.class).findByEmail(email).orElseThrow();
        assertNotEquals(PASSWORD, user.getPasswordHash());
        assertTrue(context.getBean(PasswordEncoder.class).matches(PASSWORD, user.getPasswordHash()));

        mvc.perform(apiLogin(email, PASSWORD, csrfTokens()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
        String access = login(email, csrfTokens()).access();
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles.length()").value(1))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void duplicateRegistrationDoesNotChangeTheAccountOrRevealIt() throws Exception {
        String email = uniqueEmail();
        register(email);
        UserRepository users = context.getBean(UserRepository.class);
        User initial = users.findByEmail(email).orElseThrow();
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(email.toUpperCase(Locale.ROOT), "AnotherPassword123")))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        User after = users.findByEmail(email).orElseThrow();
        assertEquals(initial.getId(), after.getId());
        assertEquals(initial.getPasswordHash(), after.getPasswordHash());
    }

    @Test
    void invalidLoginIsGenericAndRepeatedAttemptsAreLimited() throws Exception {
        String existing = uniqueEmail();
        register(existing);
        String missing = uniqueEmail();
        CsrfCredentials csrf = csrfTokens();
        for (String email : List.of(existing, missing)) {
            mvc.perform(apiLogin(email, "invalid-password", csrf))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password."));
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            mvc.perform(apiLogin(missing, "invalid-password", csrf)).andExpect(status().isUnauthorized());
        }
        mvc.perform(apiLogin(missing, "invalid-password", csrf)).andExpect(status().isTooManyRequests());
    }

    @Test
    void anonymousProtectedRouteIsRejectedAndCookieEndpointsRequireCsrf() throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(uniqueEmail(), PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/logout")).andExpect(status().isForbidden());

        mvc.perform(options("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "X-CSRF-TOKEN"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void expiredWronglySignedAndWrongAudienceTokensAreRejected() throws Exception {
        Instant now = Instant.now();
        JwtEncoder trusted = context.getBean(JwtEncoder.class);
        byte[] otherKey = new SecureRandom().generateSeed(32);
        JwtEncoder untrusted = NimbusJwtEncoder.withSecretKey(new SecretKeySpec(otherKey, "HmacSHA256"))
                .algorithm(MacAlgorithm.HS256).build();
        for (String invalid : List.of(
                "malformed",
                signedToken(trusted, "s7hab-api", now.minusSeconds(60), now.minusSeconds(5)),
                signedToken(untrusted, "s7hab-api", now, now.plusSeconds(60)),
                signedToken(trusted, "another-audience", now, now.plusSeconds(60)))) {
            mvc.perform(get("/api/v1/test-resource").header(HttpHeaders.AUTHORIZATION, "Bearer " + invalid))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void refreshRotatesAndLogoutRevokesTheReplacement() throws Exception {
        String email = uniqueEmail();
        register(email);
        CsrfCredentials csrf = csrfTokens();
        LoginSession initial = login(email, csrf);
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        String storedHash = jdbc.queryForObject("""
                SELECT t.token_hash FROM refresh_tokens t JOIN users u ON t.user_id = u.id WHERE u.email = ?
                """, String.class, email);
        assertEquals(refreshHash(initial.refresh().getValue()), storedHash);
        assertNotEquals(initial.refresh().getValue(), storedHash);

        LoginSession next = readSession(mvc.perform(withCsrf("/refresh", csrf).cookie(initial.refresh()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn().getResponse());
        assertNotEquals(initial.access(), next.access());
        assertNotEquals(initial.refresh().getValue(), next.refresh().getValue());

        mvc.perform(withCsrf("/refresh", csrf).cookie(initial.refresh())).andExpect(status().isUnauthorized());
        var loggedOut = mvc.perform(withCsrf("/logout", csrf).cookie(next.refresh()))
                .andExpect(status().isNoContent()).andReturn().getResponse();
        assertEquals(0, MockCookie.parse(loggedOut.getHeader(HttpHeaders.SET_COOKIE)).getMaxAge());
        mvc.perform(withCsrf("/refresh", csrf).cookie(next.refresh())).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshTokenIsRejected() throws Exception {
        String email = uniqueEmail();
        register(email);
        CsrfCredentials csrf = csrfTokens();
        LoginSession session = login(email, csrf);
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        var now = OffsetDateTime.now();
        assertEquals(1, jdbc.update("UPDATE refresh_tokens SET created_at = ?, expires_at = ? WHERE token_hash = ?",
                now.minusDays(2), now.minusDays(1), refreshHash(session.refresh().getValue())));
        mvc.perform(withCsrf("/refresh", csrf).cookie(session.refresh())).andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentRefreshRequestsCanOnlyConsumeATokenOnce() throws Exception {
        String email = uniqueEmail();
        register(email);
        CsrfCredentials csrf = csrfTokens();
        LoginSession first = login(email, csrf);
        Callable<Integer> refresh = () -> mvc.perform(withCsrf("/refresh", csrf).cookie(first.refresh()))
                .andReturn().getResponse().getStatus();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = executor.invokeAll(List.of(refresh, refresh), 15, TimeUnit.SECONDS);
            assertEquals(Set.of(200, 401), Set.copyOf(List.of(results.get(0).get(), results.get(1).get())));
        }
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM refresh_tokens t JOIN users u ON t.user_id = u.id
                WHERE u.email = ? AND t.revoked_at IS NULL
                """, Integer.class, email));
    }

    @Test
    void signedRolesControlAdminAndModerationRoutes() throws Exception {
        String email = uniqueEmail();
        register(email);
        CsrfCredentials csrf = csrfTokens();
        String ordinary = login(email, csrf).access();
        mvc.perform(get("/api/v1/admin/test-resource").header(HttpHeaders.AUTHORIZATION, "Bearer " + ordinary))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        grantRole(email, "MODERATOR");
        String moderator = login(email, csrf).access();
        mvc.perform(get("/api/v1/moderation/test-resource").header(HttpHeaders.AUTHORIZATION, "Bearer " + moderator))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/test-resource").header(HttpHeaders.AUTHORIZATION, "Bearer " + moderator))
                .andExpect(status().isForbidden());
        grantRole(email, "ADMIN");
        String admin = login(email, csrf).access();
        mvc.perform(get("/api/v1/admin/test-resource").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andExpect(status().isOk());
    }

    private static void grantRole(String email, String role) {
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(1, jdbc.update("""
                INSERT INTO user_roles (user_id, role_id)
                SELECT u.id, r.id FROM users u CROSS JOIN roles r WHERE u.email = ? AND r.name = ?
                """, email, role));
    }

    private static String signedToken(JwtEncoder encoder, String audience, Instant issued, Instant expires) {
        var claims = JwtClaimsSet.builder().issuer("s7hab-ma").audience(List.of(audience))
                .subject(UUID.randomUUID().toString()).issuedAt(issued).expiresAt(expires).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static String refreshHash(String token) throws Exception {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    private static void register(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registrationJson(email, PASSWORD)))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
    }

    private static String registrationJson(String email, String password) {
        return """
                {"firstName":"Leila","lastName":"Amrani","email":"%s","password":"%s"}
                """.formatted(email, password);
    }

    private static String loginJson(String email, String password) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
    }

    private static CsrfCredentials csrfTokens() throws Exception {
        var response = mvc.perform(get("/api/v1/auth/csrf").secure(true))
                .andExpect(status().isOk()).andReturn().getResponse();
        var json = context.getBean(JsonMapper.class).readTree(response.getContentAsString());
        var cookie = MockCookie.parse(response.getHeader(HttpHeaders.SET_COOKIE));
        assertEquals("__Host-s7hab-csrf", cookie.getName());
        assertTrue(cookie.getSecure() && cookie.isHttpOnly());
        return new CsrfCredentials(json.get("headerName").asString(), json.get("token").asString(), cookie);
    }

    private static MockHttpServletRequestBuilder withCsrf(String path, CsrfCredentials csrf) {
        return post("/api/v1/auth" + path).secure(true)
                .header(csrf.header(), csrf.token()).cookie(csrf.cookie());
    }

    private static MockHttpServletRequestBuilder apiLogin(String email, String password, CsrfCredentials csrf) {
        return withCsrf("/login", csrf).contentType(MediaType.APPLICATION_JSON).content(loginJson(email, password));
    }

    private static LoginSession login(String email, CsrfCredentials csrf) throws Exception {
        return readSession(mvc.perform(apiLogin(email, PASSWORD, csrf)).andExpect(status().isOk())
                .andReturn().getResponse());
    }

    private static LoginSession readSession(MockHttpServletResponse response) throws Exception {
        var cookie = MockCookie.parse(response.getHeader(HttpHeaders.SET_COOKIE));
        assertEquals("__Host-s7hab-refresh", cookie.getName());
        assertEquals("/", cookie.getPath());
        assertEquals("Strict", cookie.getSameSite());
        assertTrue(cookie.getSecure() && cookie.isHttpOnly());
        assertTrue(cookie.getMaxAge() > 0);
        var json = context.getBean(JsonMapper.class).readTree(response.getContentAsString());
        return new LoginSession(json.get("accessToken").asString(), cookie);
    }

    private record CsrfCredentials(String header, String token, Cookie cookie) {
    }

    private record LoginSession(String access, Cookie refresh) {
    }

    @Test
    void userCanCreateAndReadOwnProfileWithAnAccessTokenFromLogin() throws Exception {
        String email = uniqueEmail();
        register(email);
        UUID userId = context.getBean(UserRepository.class).findByEmail(email).orElseThrow().getId();
        String bearer = "Bearer " + login(email, csrfTokens()).access();

        mvc.perform(get("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"bio":"About me"}
                                """))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(profileJson("Rabat")))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/v1/users/me/profile"))
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.profileType").value("STUDENT"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
        mvc.perform(get("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("Rabat"))
                .andExpect(jsonPath("$.bio").value("Near campus"))
                .andExpect(jsonPath("$.profilePictureKey").value("profiles/avatar.webp"));
    }

    @Test
    void putReplacesAProfileAndPatchPreservesOmittedFieldsAndClearsNullOptionals() throws Exception {
        TestIdentity owner = testIdentity();
        mvc.perform(profilePut(owner, profileJson("Rabat"))).andExpect(status().isCreated());
        mvc.perform(patch("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"bio":null,"profilePictureKey":null,"profileType":"INTERN"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileType").value("INTERN"))
                .andExpect(jsonPath("$.city").value("Rabat"))
                .andExpect(jsonPath("$.bio").doesNotExist())
                .andExpect(jsonPath("$.profilePictureKey").doesNotExist());

        mvc.perform(profilePut(owner, """
                        {"city":"الرباط","profileType":"PROFESSIONAL"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.city").value("الرباط"))
                .andExpect(jsonPath("$.profileType").value("PROFESSIONAL"))
                .andExpect(jsonPath("$.bio").doesNotExist());
    }

    @Test
    void preferenceRequiresAProfileAndCanBeCreatedAndReplaced() throws Exception {
        TestIdentity owner = testIdentity();
        mvc.perform(preferencesPut(owner, preferencesJson("0", "2500.50"))).andExpect(status().isNotFound());
        mvc.perform(profilePut(owner, profileJson("Rabat"))).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(preferencesPut(owner, preferencesJson("0", "2500.50")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.petsPreference").value("PET_FRIENDLY"));
        mvc.perform(preferencesPut(owner, preferencesJson("2000", "2000")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.budgetMin").value(2000));
        mvc.perform(get("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.budgetMax").value(2000))
                .andExpect(jsonPath("$.preferredCity").value("Salé"));
    }

    @Test
    void publicProfileExposesOnlyItsWhitelistedFields() throws Exception {
        TestIdentity owner = testIdentity();
        mvc.perform(profilePut(owner, profileJson("Rabat"))).andExpect(status().isCreated());
        mvc.perform(preferencesPut(owner, preferencesJson("1500", "2500"))).andExpect(status().isCreated());

        var response = mvc.perform(get("/api/v1/users/{id}/profile", owner.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(owner.id().toString()))
                .andExpect(jsonPath("$.firstName").value("Leila"))
                .andExpect(jsonPath("$.bio").value("Near campus"))
                .andExpect(jsonPath("$.city").value("Rabat"))
                .andExpect(jsonPath("$.profileType").value("STUDENT"))
                .andReturn().getResponse();
        var json = context.getBean(JsonMapper.class).readTree(response.getContentAsString());
        assertEquals(Set.of("userId", "firstName", "bio", "city", "profileType"), json.propertyNames());

        mvc.perform(get("/api/v1/users/{id}/profile", UUID.randomUUID()))
                .andExpect(status().isNotFound());
        context.getBean(JdbcTemplate.class).update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", owner.id());
        mvc.perform(get("/api/v1/users/{id}/profile", owner.id())).andExpect(status().isNotFound());
        mvc.perform(profilePut(owner, profileJson("Salé"))).andExpect(status().isUnauthorized());
    }

    @Test
    void profileWritesRequireBearerAndCannotTargetAnotherUserOrSetVerification() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity other = testIdentity();
        mvc.perform(profilePut(owner, profileJson("Rabat"))).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/users/me/profile")).andExpect(status().isUnauthorized());
        mvc.perform(head("/api/v1/users/me/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me/preferences")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/users/me/profile").contentType(MediaType.APPLICATION_JSON)
                        .content(profileJson("Rabat"))).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/users/me/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"city":"Salé"}
                                """)).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/users/me/preferences").contentType(MediaType.APPLICATION_JSON)
                        .content(preferencesJson("0", "2500"))).andExpect(status().isUnauthorized());

        mvc.perform(put("/api/v1/users/{id}/profile", owner.id())
                        .header(HttpHeaders.AUTHORIZATION, other.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(profileJson("Salé")))
                .andExpect(status().isMethodNotAllowed());
        mvc.perform(profilePut(other, """
                        {"userId":"%s","city":"Salé","profileType":"INTERN"}
                        """.formatted(owner.id())))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"verificationStatus":"APPROVED"}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/users/{id}/profile", owner.id()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Rabat"));
    }

    @Test
    void profileAndBudgetValidationUseTheCommonErrorFormat() throws Exception {
        TestIdentity owner = testIdentity();
        for (String payload : List.of(
                """
                {"profileType":"STUDENT"}
                """,
                profileJson("123"),
                profileJson("Rabat").replace("STUDENT", "UNKNOWN"),
                """
                {"city":"Rabat","profileType":0}
                """,
                profileJson("Rabat").replace("Near campus", "x".repeat(1001)),
                profileJson("Rabat").replace("profiles/avatar.webp", "../private/identity.webp"))) {
            mvc.perform(profilePut(owner, payload)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        mvc.perform(profilePut(owner, profileJson("Rabat"))).andExpect(status().isCreated());
        for (String patchBody : List.of("{}", "{\"city\":null}", "{\"profileType\":null}")) {
            mvc.perform(patch("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, owner.bearer())
                            .contentType(MediaType.APPLICATION_JSON).content(patchBody))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(preferencesPut(owner, preferencesJson("2500", "2000")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("budgetRangeValid"));
        for (String payload : List.of(preferencesJson("-1", "2500"),
                preferencesJson("1.001", "2500"),
                preferencesJson("0", "10000000000"),
                preferencesJson("0", "2500").replace("PET_FRIENDLY", "UNKNOWN"))) {
            mvc.perform(preferencesPut(owner, payload)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void concurrentProfileCreationAndDatabaseUniquenessAllowOnlyOneProfilePerUser() throws Exception {
        TestIdentity owner = testIdentity();
        Callable<Integer> creation = () -> mvc.perform(profilePut(owner, profileJson("Rabat")))
                .andReturn().getResponse().getStatus();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = executor.invokeAll(List.of(creation, creation), 15, TimeUnit.SECONDS);
            assertEquals(Set.of(200, 201), Set.copyOf(List.of(results.get(0).get(), results.get(1).get())));
        }
        JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE user_id = ?",
                Integer.class, owner.id()));
        assertThrows(DuplicateKeyException.class, () -> jdbc.update("""
                INSERT INTO user_profiles (id, user_id, city, profile_type, created_at, updated_at)
                VALUES (?, ?, 'Rabat', 'STUDENT', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), owner.id()));

        mvc.perform(preferencesPut(owner, preferencesJson("0", "2500"))).andExpect(status().isCreated());
        UUID profileId = jdbc.queryForObject("SELECT id FROM user_profiles WHERE user_id = ?", UUID.class, owner.id());
        assertThrows(DuplicateKeyException.class, () -> jdbc.update("""
                INSERT INTO roommate_preferences (id, profile_id, budget_min, budget_max, preferred_city,
                    smoking_preference, pets_preference, lifestyle_preference, created_at, updated_at)
                VALUES (?, ?, 1000, 2000, 'Rabat', 'ANY', 'ANY', 'ANY', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), profileId));
    }

    private static TestIdentity testIdentity() {
        User user = context.getBean(UserRepository.class).save(new User("Leila", "PrivateLastName", uniqueEmail(),
                "unusable-test-password-hash", "+212600000000", null));
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("s7hab-ma").audience(List.of("s7hab-api"))
                .subject(user.getId().toString()).issuedAt(now).expiresAt(now.plusSeconds(120)).build();
        String token = context.getBean(JwtEncoder.class)
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new TestIdentity(user.getId(), "Bearer " + token);
    }

    private static MockHttpServletRequestBuilder profilePut(TestIdentity identity, String json) {
        return put("/api/v1/users/me/profile").header(HttpHeaders.AUTHORIZATION, identity.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static MockHttpServletRequestBuilder preferencesPut(TestIdentity identity, String json) {
        return put("/api/v1/users/me/preferences").header(HttpHeaders.AUTHORIZATION, identity.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static String profileJson(String city) {
        return """
                {"bio":"Near campus","city":"%s","profileType":"STUDENT","profilePictureKey":"profiles/avatar.webp"}
                """.formatted(city);
    }

    private static String preferencesJson(String min, String max) {
        return """
                {"budgetMin":%s,"budgetMax":%s,"preferredCity":"Salé","smokingPreference":"SMOKE_FREE",
                 "petsPreference":"PET_FRIENDLY","lifestylePreference":"QUIET"}
                """.formatted(min, max);
    }

    private record TestIdentity(UUID id, String bearer) {
    }

    @Test
    void createsBothListingTypesAsDraftsAndListsThemOnlyForTheOwner() throws Exception {
        TestIdentity owner = testIdentity();
        UUID offer = createListing(owner, "OFFER", "Rabat", "1800");
        UUID search = createListing(owner, "LOOKING_FOR_ROOMMATE", "Salé", "1300");

        mvc.perform(get("/api/v1/listings/{id}", offer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/listings/{id}", search).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.listingType").value("LOOKING_FOR_ROOMMATE"));
        mvc.perform(get("/api/v1/users/me/listings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me/listings").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].status").value("DRAFT"));
    }

    @Test
    void publicSearchCombinesFiltersAndPaginatesInBudgetOrder() throws Exception {
        TestIdentity owner = testIdentity();
        String city = "Rabat " + UUID.randomUUID().toString().substring(0, 8);
        UUID expensive = createListing(owner, "OFFER", city, "2200");
        UUID affordable = createListing(owner, "OFFER", city, "1800.50");
        UUID wrongType = createListing(owner, "LOOKING_FOR_ROOMMATE", city, "1900");
        UUID overBudget = createListing(owner, "OFFER", city, "3000");
        UUID later = createListing(owner, listingJson("OFFER", city, "1950").replace("2027-01-15", "2027-02-01"));
        UUID paused = createListing(owner, "OFFER", city, "2000");
        for (UUID id : List.of(expensive, affordable, wrongType, overBudget, later, paused)) {
            setListingStatus(owner, id, "ACTIVE").andExpect(status().isOk());
        }
        setListingStatus(owner, paused, "PAUSED").andExpect(status().isOk());

        mvc.perform(listingSearch(city).param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(affordable.toString()))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(listingSearch(city).param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(expensive.toString()));
        mvc.perform(get("/api/v1/listings/{id}", affordable))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.ownerId").value(owner.id().toString()))
                .andExpect(jsonPath("$.owner").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());
    }

    @Test
    void favoritesArePrivateIdempotentAndRetainWithdrawnOrDeletedListings() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity member = testIdentity();
        TestIdentity outsider = testIdentity();
        UUID id = createListing(owner, "OFFER", "Rabat", "2500");
        String base = "/api/v1/users/me/favorites";

        mvc.perform(put(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isNotFound());
        setListingStatus(owner, id, "ACTIVE").andExpect(status().isOk());
        mvc.perform(get("/api/v1/listings/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.monthlyBudget").value(2500));
        mvc.perform(get(base)).andExpect(status().isUnauthorized());

        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                    .andExpect(status().isNoContent());
        }
        assertNotificationCount(owner, "LISTING_FAVORITED", 1);
        assertNotificationCount(member, "LISTING_FAVORITED", 0);
        var jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM listing_favorites WHERE user_id = ? AND listing_id = ?",
                Long.class, member.id(), id));
        mvc.perform(get(base + "/status").param("ids", id.toString(), UUID.randomUUID().toString())
                        .header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isOk()).andExpect(content().json("[\"" + id + "\"]"));
        mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(delete(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isNoContent());

        setListingStatus(owner, id, "PAUSED").andExpect(status().isOk());
        mvc.perform(get("/api/v1/listings/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].listingId").value(id.toString()));
        mvc.perform(delete("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].title").value("Room near campus"));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(delete(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                    .andExpect(status().isNoContent());
        }
        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM listing_favorites WHERE user_id = ?",
                Long.class, member.id()));
    }

    @Test
    void concurrentFavoriteRequestsPersistOnlyOneRowForTheSameMemberAndListing() throws Exception {
        var owner = testIdentity();
        var member = testIdentity();
        var listing = createListing(owner, "OFFER", "Rabat", "1800");
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        Callable<Integer> save = () -> mvc.perform(put("/api/v1/users/me/favorites/{id}", listing)
                        .header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andReturn().getResponse().getStatus();

        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = executor.invokeAll(List.of(save, save), 15, TimeUnit.SECONDS);
            for (var result : results) {
                assertEquals(204, result.get());
            }
        }

        assertEquals(1L, context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT COUNT(*) FROM listing_favorites WHERE user_id = ? AND listing_id = ?",
                Long.class, member.id(), listing));
    }

    @Test
    void favoritesValidatePaginationAndListingIdentifiers() throws Exception {
        var member = testIdentity();
        String base = "/api/v1/users/me/favorites";
        mvc.perform(get(base).param("page", "-1").header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(base).param("size", "101").header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(base + "/status").param("ids", "not-a-uuid").header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isBadRequest());
        mvc.perform(put(base + "/{id}", UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void validatesListingPayloadAndSearchParameters() throws Exception {
        TestIdentity owner = testIdentity();
        for (String payload : List.of(listingJson("OFFER", "Rabat", "0"),
                listingJson("OFFER", "Rabat", "1.123"),
                listingJson("OFFER", "Rabat", "2000").replace("Room near campus", "x".repeat(161)),
                listingJson("OFFER", "Rabat", "2000").replace("Quiet home", "x".repeat(4001)),
                listingJson("INVALID", "Rabat", "2000"),
                listingJson("OFFER", "Rabat", "2000").stripTrailing().replace("}", ",\"ownerId\":\"other\"}"))) {
            mvc.perform(post("/api/v1/listings").header(HttpHeaders.AUTHORIZATION, owner.bearer())
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }
        mvc.perform(get("/api/v1/listings").param("minBudget", "2000").param("maxBudget", "1000"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/listings").param("sort", "owner.passwordHash,asc"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/listings").param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyTheOwnerCanUpdateAndDriveTheListingLifecycle() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity other = testIdentity();
        UUID id = createListing(owner, "OFFER", "Rabat", "1800");
        mvc.perform(put("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, other.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(listingJson("OFFER", "Salé", "2100")))
                .andExpect(status().isNotFound());
        setListingStatus(other, id, "ACTIVE").andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, other.bearer()))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(listingJson("OFFER", "Salé", "2100")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.monthlyBudget").value(2100))
                .andExpect(jsonPath("$.city").value("Salé"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
        setListingStatus(owner, id, "PAUSED").andExpect(status().isConflict());
        setListingStatus(owner, id, "ACTIVE").andExpect(status().isOk());
        setListingStatus(owner, id, "PAUSED").andExpect(status().isOk());
        mvc.perform(get("/api/v1/listings/{id}", id)).andExpect(status().isNotFound());
        setListingStatus(owner, id, "ACTIVE").andExpect(status().isOk());
        setListingStatus(owner, id, "CLOSED").andExpect(status().isOk());
        setListingStatus(owner, id, "ACTIVE").andExpect(status().isConflict());
        mvc.perform(get("/api/v1/listings/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(delete("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/listings/{id}", id).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void imageAccessFollowsListingVisibilityAndDeletionRemovesStoredFiles() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity other = testIdentity();
        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");
        UUID unrelatedListing = createListing(owner, "OFFER", "Salé", "1500");
        var png = new MockMultipartFile("file", "../../photo.svg", "application/octet-stream", smallPng());
        mvc.perform(imageUpload(other, listing, png)).andExpect(status().isNotFound());
        var response = mvc.perform(imageUpload(owner, listing, png))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayOrder").value(0))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andReturn().getResponse();
        UUID first = responseId(response);
        String url = response.getHeader(HttpHeaders.LOCATION);
        Path firstFile = storedImage(first);
        assertTrue(Files.isRegularFile(firstFile));
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG));
        mvc.perform(delete(url).header(HttpHeaders.AUTHORIZATION, other.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/listings/{id}/images/{imageId}", unrelatedListing, first)
                        .header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNotFound());

        UUID second = responseId(mvc.perform(imageUpload(owner, listing, png)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayOrder").value(1)).andReturn().getResponse());
        Path secondFile = storedImage(second);
        mvc.perform(imageUpload(owner, listing, png)).andExpect(status().isConflict());
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG));

        mvc.perform(delete(url).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNoContent());
        assertFalse(Files.exists(firstFile));
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/listings/{id}", listing).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNoContent());
        assertFalse(Files.exists(secondFile));
        assertEquals(0, context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT COUNT(*) FROM listing_images WHERE listing_id = ?", Integer.class, listing));
    }

    @Test
    void rejectsSpoofedAndOversizedImages() throws Exception {
        TestIdentity owner = testIdentity();
        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");
        var spoofed = new MockMultipartFile("file", "photo.png", "image/png",
                "<svg>not an image</svg>".getBytes(StandardCharsets.UTF_8));
        mvc.perform(imageUpload(owner, listing, spoofed)).andExpect(status().isUnsupportedMediaType());
        var oversized = new MockMultipartFile("file", "photo.png", "image/png", new byte[1025]);
        mvc.perform(imageUpload(owner, listing, oversized)).andExpect(status().is(413));
        mvc.perform(get("/api/v1/listings/{id}", listing).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.images.length()").value(0));
    }

    private static MockHttpServletRequestBuilder listingSearch(String city) {
        return get("/api/v1/listings").param("city", city).param("neighborhood", "Agdal")
                .param("listingType", "OFFER").param("minBudget", "1700").param("maxBudget", "2400")
                .param("availableFrom", "2027-01-16").param("size", "1").param("sort", "monthlyBudget,asc");
    }

    private static UUID createListing(TestIdentity owner, String type, String city, String budget) throws Exception {
        return createListing(owner, listingJson(type, city, budget));
    }

    private static UUID createListing(TestIdentity owner, String payload) throws Exception {
        return responseId(mvc.perform(post("/api/v1/listings").header(HttpHeaders.AUTHORIZATION, owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse());
    }

    private static ResultActions setListingStatus(TestIdentity owner, UUID id, String state) throws Exception {
        return mvc.perform(patch("/api/v1/listings/{id}/status", id).header(HttpHeaders.AUTHORIZATION, owner.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + state + "\"}"));
    }

    private static RequestBuilder imageUpload(TestIdentity identity, UUID listing, MockMultipartFile image) {
        return multipart("/api/v1/listings/{id}/images", listing).file(image)
                .header(HttpHeaders.AUTHORIZATION, identity.bearer());
    }

    private static UUID responseId(MockHttpServletResponse response) throws Exception {
        return UUID.fromString(context.getBean(JsonMapper.class).readTree(response.getContentAsString())
                .get("id").asString());
    }

    private static Path storedImage(UUID id) {
        return listingStorage.resolve(context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT storage_key FROM listing_images WHERE id = ?", String.class, id));
    }

    private static byte[] smallPng() throws Exception {
        var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static String listingJson(String type, String city, String budget) {
        return """
                {"title":"Room near campus","description":"Quiet home","listingType":"%s","city":"%s",
                 "neighborhood":"Agdal","monthlyBudget":%s,"genderPreference":"ANY","availableFrom":"2027-01-15"}
                """.formatted(type, city, budget);
    }

    @Test
    void advancedSearchKeepsPrivateStatusesScopedToTheCaller() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity other = testIdentity();
        String city = "Oujda";
        UUID ownerDraft = createListing(owner, "OFFER", city, "1800");
        createListing(other, "OFFER", city, "1800");
        UUID active = createListing(other, "OFFER", city, "1800");
        setListingStatus(other, active, "ACTIVE").andExpect(status().isOk());

        mvc.perform(get("/api/v1/listings/search").param("city", city))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(active.toString()));
        mvc.perform(get("/api/v1/listings").param("city", city))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(active.toString()));
        mvc.perform(get("/api/v1/listings/search").param("status", "DRAFT"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/listings/search").param("status", "DRAFT")
                        .header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(ownerDraft.toString()));
        mvc.perform(get("/api/v1/listings/search").param("status", "PUBLISHED"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void recommendationsFilterBeforeRankingAndPaginateByTheSameScoreAsDetails() throws Exception {
        TestIdentity seeker = testIdentity();
        TestIdentity owner = testIdentity();
        TestIdentity suspendedOwner = testIdentity();
        String city = "Meknès";
        saveMatchingPreferences(seeker, city, "1500", "2500");

        UUID best = createListing(owner, withLifestyle(listingJson("OFFER", city, "2000"), "QUIET"));
        UUID partial = createListing(owner, withLifestyle(listingJson("OFFER", city, "1000")
                .replace("Agdal", "Hamria"), "SOCIAL"));
        UUID missing = createListing(owner, listingJson("OFFER", city, "1900")
                .replace("Agdal", "Hamria").replace("2027-01-15", "2027-02-01"));
        UUID wrongCity = createListing(owner, withLifestyle(listingJson("OFFER", "Fès", "2000"), "QUIET"));
        UUID expensive = createListing(owner, withLifestyle(listingJson("OFFER", city, "2600"), "QUIET"));
        UUID own = createListing(seeker, withLifestyle(listingJson("OFFER", city, "2000"), "QUIET"));
        UUID paused = createListing(owner, withLifestyle(listingJson("OFFER", city, "2000"), "QUIET"));
        UUID suspended = createListing(suspendedOwner, withLifestyle(listingJson("OFFER", city, "2000"), "QUIET"));
        for (UUID id : List.of(best, partial, missing, wrongCity, expensive, paused)) {
            setListingStatus(owner, id, "ACTIVE").andExpect(status().isOk());
        }
        setListingStatus(seeker, own, "ACTIVE").andExpect(status().isOk());
        setListingStatus(owner, paused, "PAUSED").andExpect(status().isOk());
        setListingStatus(suspendedOwner, suspended, "ACTIVE").andExpect(status().isOk());
        context.getBean(JdbcTemplate.class).update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", suspendedOwner.id());

        List<UUID> expectedIds = List.of(best, partial, missing);
        List<Double> expectedScores = List.of(100.0, 45.0, 40.0);
        for (int index = 0; index < expectedIds.size(); index++) {
            mvc.perform(get("/api/v1/users/me/recommendations").header(HttpHeaders.AUTHORIZATION, seeker.bearer())
                            .param("page", String.valueOf(index)).param("size", "1"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andExpect(jsonPath("$.items[0].listing.id").value(expectedIds.get(index).toString()))
                    .andExpect(jsonPath("$.items[0].score").value(expectedScores.get(index)))
                    .andExpect(jsonPath("$.items[0].listing.images").doesNotExist())
                    .andExpect(jsonPath("$.items[0].listing.ownerId").doesNotExist());
            mvc.perform(compatibility(seeker, expectedIds.get(index)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.score").value(expectedScores.get(index)));
        }

        mvc.perform(compatibility(seeker, partial))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchedCriteria[0].criterion").value("AVAILABILITY"))
                .andExpect(jsonPath("$.unmatchedCriteria[0].outcome").value("PARTIAL"))
                .andExpect(jsonPath("$.reasons[0]").value("The price is below the minimum of your preferred budget range."));
        mvc.perform(compatibility(seeker, expensive)).andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false)).andExpect(jsonPath("$.score").value(0.0))
                .andExpect(jsonPath("$.reasons[0]").value("The listing exceeds your maximum budget."));
        mvc.perform(compatibility(seeker, own)).andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(false));
        mvc.perform(compatibility(seeker, paused)).andExpect(status().isNotFound());
        mvc.perform(compatibility(seeker, suspended)).andExpect(status().isNotFound());
    }

    @Test
    void matchingRequiresAuthenticationAndPreferencesAndValidatesPagination() throws Exception {
        TestIdentity seeker = testIdentity();
        TestIdentity owner = testIdentity();
        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());

        mvc.perform(get("/api/v1/users/me/recommendations")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/listings/{id}/compatibility", listing)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me/recommendations").header(HttpHeaders.AUTHORIZATION, seeker.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(compatibility(seeker, listing)).andExpect(status().isNotFound());

        saveMatchingPreferences(seeker, "Rabat", "0", "0");
        mvc.perform(get("/api/v1/users/me/recommendations").header(HttpHeaders.AUTHORIZATION, seeker.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/users/me/recommendations").param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, seeker.bearer())).andExpect(status().isBadRequest());
    }

    private static void saveMatchingPreferences(TestIdentity owner, String city, String min, String max) throws Exception {
        mvc.perform(profilePut(owner, profileJson(city))).andExpect(status().isCreated());
        String preferences = preferencesJson(min, max).replace("Salé", city).stripTrailing().replace("}",
                ",\"preferredNeighborhood\":\"Agdal\",\"desiredMoveInDate\":\"2027-01-16\"}");
        mvc.perform(preferencesPut(owner, preferences))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.preferredNeighborhood").value("Agdal"))
                .andExpect(jsonPath("$.desiredMoveInDate").value("2027-01-16"));
    }

    private static String withLifestyle(String listing, String lifestyle) {
        return listing.stripTrailing().replace("}", ",\"lifestyle\":\"" + lifestyle + "\"}");
    }

    private static MockHttpServletRequestBuilder compatibility(TestIdentity user, UUID listing) {
        return get("/api/v1/listings/{id}/compatibility", listing).header(HttpHeaders.AUTHORIZATION, user.bearer());
    }

    @Test
    void createsAndReusesAConversationInBothDirectionsAndProtectsListingHistory() throws Exception {
        TestIdentity visitor = testIdentity();
        TestIdentity owner = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");

        mvc.perform(startConversation(visitor, listing, null)).andExpect(status().isNotFound());
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        mvc.perform(startConversation(owner, listing, null)).andExpect(status().isBadRequest());
        mvc.perform(startConversation(visitor, listing, visitor.id())).andExpect(status().isBadRequest());
        mvc.perform(startConversation(visitor, listing, stranger.id())).andExpect(status().isNotFound());
        var created = mvc.perform(startConversation(visitor, listing, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.listing.id").value(listing.toString()))
                .andExpect(jsonPath("$.listing.visible").value(true))
                .andExpect(jsonPath("$.unreadCount").value(0))
                .andExpect(jsonPath("$.lastMessage").doesNotExist())
                .andExpect(jsonPath("$.otherParticipant.id").value(owner.id().toString()))
                .andExpect(jsonPath("$.otherParticipant.firstName").value("Leila"))
                .andExpect(jsonPath("$.otherParticipant.email").doesNotExist())
                .andExpect(jsonPath("$.otherParticipant.phoneNumber").doesNotExist())
                .andReturn().getResponse();
        UUID conversation = responseId(created);
        assertEquals("/api/v1/conversations/" + conversation, created.getHeader(HttpHeaders.LOCATION));
        mvc.perform(startConversation(owner, listing, visitor.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(conversation.toString()));
        mvc.perform(startConversation(visitor, listing, owner.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(conversation.toString()));
        mvc.perform(delete("/api/v1/listings/{id}", listing).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        setListingStatus(owner, listing, "PAUSED").andExpect(status().isOk());
        mvc.perform(conversation(visitor, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.listing.visible").value(false))
                .andExpect(jsonPath("$.listing.title").doesNotExist());
        mvc.perform(conversation(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.listing.status").value("PAUSED"));
        mvc.perform(sendMessage(visitor, conversation, "Can we still talk?")).andExpect(status().isCreated());
    }

    @Test
    void stompAuthenticatesScopesSubscriptionsAndDeliversOnlyCommittedNotifications() throws Exception {
        var owner = testIdentity();
        var outsider = testIdentity();
        var ownerTicket = notificationTicket(owner);
        var outsiderTicket = notificationTicket(outsider);
        mvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerTicket))
                .andExpect(status().isUnauthorized());

        try (var invalid = openStomp(); var forbidden = openStomp(); var receiver = openStomp(); var other = openStomp()) {
            invalid.connect("invalid-token");
            invalid.await("ERROR");
            forbidden.connect(outsiderTicket);
            forbidden.await("CONNECTED");
            forbidden.send("SUBSCRIBE\nid:bad\ndestination:/user/" + owner.id() + "/queue/notifications\n\n");
            forbidden.await("ERROR");

            receiver.connect(ownerTicket);
            receiver.await("CONNECTED");
            other.connect(outsiderTicket);
            other.await("CONNECTED");
            for (var socket : List.of(receiver, other)) {
                socket.send("SUBSCRIBE\nid:inbox\ndestination:/user/queue/notifications\n\n");
            }
            var registry = context.getBean(org.springframework.messaging.simp.user.SimpUserRegistry.class);
            long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!(hasSubscription(registry, owner.id()) && hasSubscription(registry, outsider.id()))) {
                assertTrue(System.nanoTime() < limit, "STOMP subscriptions were not registered");
                Thread.sleep(20);
            }
            var transaction = new org.springframework.transaction.support.TransactionTemplate(
                    context.getBean(org.springframework.transaction.PlatformTransactionManager.class));
            var event = new ma.s7hab.backend.messaging.MessageSentEvent(UUID.randomUUID(), owner.id());
            transaction.executeWithoutResult(state -> {
                context.publishEvent(event);
                state.setRollbackOnly();
            });
            transaction.executeWithoutResult(state -> context.publishEvent(event));
            String message = receiver.await("MESSAGE");
            var response = mvc.perform(get("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                    .andReturn().getResponse();
            var item = context.getBean(JsonMapper.class).readTree(response.getContentAsByteArray()).path("items").get(0);
            assertEquals(item.path("id").asText(), message.substring(message.indexOf("\n\n") + 2));
            assertNull(other.frames.poll(350, TimeUnit.MILLISECONDS));
            assertNull(receiver.frames.poll(350, TimeUnit.MILLISECONDS));
        }
    }

    private static boolean hasSubscription(org.springframework.messaging.simp.user.SimpUserRegistry registry, UUID id) {
        var user = registry.getUser(id.toString());
        return user != null && user.getSessions().stream().anyMatch(session -> !session.getSubscriptions().isEmpty());
    }

    private static String notificationTicket(TestIdentity user) throws Exception {
        var response = mvc.perform(post("/api/v1/notifications/socket-ticket")
                        .header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse();
        return context.getBean(JsonMapper.class).readTree(response.getContentAsByteArray()).path("token").asText();
    }

    private static StompProbe openStomp() throws Exception {
        var probe = new StompProbe();
        var port = context.getEnvironment().getRequiredProperty("local.server.port");
        probe.socket = java.net.http.HttpClient.newHttpClient().newWebSocketBuilder()
                .header("Origin", "http://localhost:3000").subprotocols("v12.stomp")
                .buildAsync(java.net.URI.create("ws://127.0.0.1:" + port + "/ws/notifications"), probe)
                .get(5, TimeUnit.SECONDS);
        return probe;
    }

    private static final class StompProbe implements java.net.http.WebSocket.Listener, AutoCloseable {
        private final java.util.concurrent.BlockingQueue<String> frames = new java.util.concurrent.LinkedBlockingQueue<>();
        private final StringBuilder buffer = new StringBuilder();
        private java.net.http.WebSocket socket;

        @Override
        public java.util.concurrent.CompletionStage<?> onText(java.net.http.WebSocket source, CharSequence text, boolean last) {
            for (int index = 0; index < text.length(); index++) {
                char character = text.charAt(index);
                if (character == '\0') {
                    frames.add(buffer.toString());
                    buffer.setLength(0);
                } else {
                    buffer.append(character);
                }
            }
            source.request(1);
            return null;
        }

        void connect(String token) {
            send("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer " + token + "\n\n");
        }

        void send(String frame) {
            socket.sendText(frame + '\0', true).join();
        }

        String await(String command) throws InterruptedException {
            String frame = frames.poll(5, TimeUnit.SECONDS);
            assertNotNull(frame, "Missing STOMP frame " + command);
            assertTrue(frame.startsWith(command + "\n"), "Unexpected STOMP frame: " + frame);
            return frame;
        }

        @Override
        public void close() {
            if (socket != null) socket.abort();
        }
    }

    @Test
    void notificationPreferencesDefaultToEnabledAndGateOnlyFutureMessagesForTheirOwner() throws Exception {
        var sender = testIdentity();
        var recipient = testIdentity();
        var outsider = testIdentity();
        var conversation = createMessagingFixture(sender, recipient);
        String path = "/api/v1/notification-preferences";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        var defaults = mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messagesEnabled").value(true))
                .andExpect(jsonPath("$.visitsEnabled").value(true))
                .andExpect(jsonPath("$.verificationEnabled").value(true))
                .andExpect(jsonPath("$.reviewsEnabled").value(true))
                .andExpect(jsonPath("$.expensesEnabled").value(true))
                .andExpect(jsonPath("$.favoritesEnabled").value(true))
                .andExpect(jsonPath("$.userId").doesNotExist()).andReturn().getResponse();
        var jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM notification_preferences WHERE user_id = ?",
                Integer.class, recipient.id()));
        var values = context.getBean(JsonMapper.class).readTree(defaults.getContentAsByteArray());
        var disabled = context.getBean(JsonMapper.class).createObjectNode().setAll((tools.jackson.databind.node.ObjectNode) values)
                .put("messagesEnabled", false);
        var injected = disabled.deepCopy().put("userId", outsider.id().toString());
        mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, recipient.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(injected.toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, recipient.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"messagesEnabled\":false}"))
                .andExpect(status().isBadRequest());

        mvc.perform(sendMessage(sender, conversation, "Avant le changement")).andExpect(status().isCreated());
        assertNotificationCount(recipient, "MESSAGE_RECEIVED", 1);
        mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, recipient.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(disabled.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messagesEnabled").value(false));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messagesEnabled").value(true));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messagesEnabled").value(false));
        mvc.perform(sendMessage(sender, conversation, "Pendant la désactivation")).andExpect(status().isCreated());
        assertNotificationCount(recipient, "MESSAGE_RECEIVED", 1);
        mvc.perform(put(path).header(HttpHeaders.AUTHORIZATION, recipient.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(values.toString()))
                .andExpect(status().isOk());
        mvc.perform(sendMessage(sender, conversation, "Après la réactivation")).andExpect(status().isCreated());
        assertNotificationCount(recipient, "MESSAGE_RECEIVED", 2);
    }

    @Test
    void searchAlertsValidateBudgetsAndRemainPrivateThroughoutTheirLifecycle() throws Exception {
        var member = testIdentity();
        var stranger = testIdentity();
        String base = "/api/v1/search-alerts";
        mvc.perform(get(base)).andExpect(status().isUnauthorized());
        mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, member.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Budget invalide","minBudget":3000,"maxBudget":2000}
                        """)).andExpect(status().isBadRequest());
        mvc.perform(post(base).header(HttpHeaders.AUTHORIZATION, member.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Invalid","userId":"%s"}
                        """.formatted(stranger.id()))).andExpect(status().isBadRequest());
        UUID id = createSearchAlert(member, """
                {"name":"  Rabat  ","city":"Rabat","maxBudget":3000,"listingType":"OFFER"}
                """);
        mvc.perform(get(base).param("size", "1").header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Rabat"));
        mvc.perform(get(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, stranger.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(put(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, stranger.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Autre\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch(base + "/{id}/status", id).header(HttpHeaders.AUTHORIZATION, stranger.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, stranger.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(put(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, member.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sans limite\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Sans limite"))
                .andExpect(jsonPath("$.maxBudget").doesNotExist()).andExpect(jsonPath("$.active").value(true));
        mvc.perform(patch(base + "/{id}/status", id).header(HttpHeaders.AUTHORIZATION, member.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(delete(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void publishingMatchesOnlyEligibleSearchAlertsAndRepublishingDoesNotDuplicateDelivery() throws Exception {
        var owner = testIdentity();
        var match = testIdentity();
        var muted = testIdentity();
        var paused = testIdentity();
        var mismatch = testIdentity();
        var exact = """
                {"name":"Rabat","city":"Rabat","minBudget":1800,"maxBudget":1800,
                 "listingType":"OFFER","moveInDate":"2027-01-15"}
                """;
        UUID exactId = createSearchAlert(match, exact);
        createSearchAlert(match, "{\"name\":\"Tous les critères facultatifs\"}");
        createSearchAlert(owner, exact);
        createSearchAlert(muted, exact);
        UUID pausedId = createSearchAlert(paused, exact);
        mvc.perform(patch("/api/v1/search-alerts/{id}/status", pausedId).header(HttpHeaders.AUTHORIZATION, paused.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk());
        createSearchAlert(mismatch, exact.replace("Rabat", "rabat"));
        createSearchAlert(mismatch, exact.replace("1800", "1799.99"));
        createSearchAlert(mismatch, exact.replace("OFFER", "LOOKING_FOR_ROOMMATE"));
        createSearchAlert(mismatch, exact.replace("2027-01-15", "2027-01-14"));
        var preferences = """
                {"messagesEnabled":true,"visitsEnabled":true,"verificationEnabled":true,
                 "reviewsEnabled":true,"expensesEnabled":true,"favoritesEnabled":true}
                """;
        mvc.perform(put("/api/v1/notification-preferences").header(HttpHeaders.AUTHORIZATION, muted.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(preferences.replace("}", ",\"searchAlertsEnabled\":false}")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.searchAlertsEnabled").value(false));
        mvc.perform(put("/api/v1/notification-preferences").header(HttpHeaders.AUTHORIZATION, muted.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(preferences))
                .andExpect(status().isOk()).andExpect(jsonPath("$.searchAlertsEnabled").value(false));

        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");
        assertNotificationCount(match, "SEARCH_ALERT_MATCH", 0);
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        assertNotificationCount(match, "SEARCH_ALERT_MATCH", 2);
        for (var skipped : List.of(owner, muted, paused, mismatch)) {
            assertNotificationCount(skipped, "SEARCH_ALERT_MATCH", 0);
        }
        var jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM search_alert_deliveries WHERE alert_id = ? AND listing_id = ?
                """, Integer.class, exactId, listing));
        mvc.perform(delete("/api/v1/notifications").header(HttpHeaders.AUTHORIZATION, match.bearer()))
                .andExpect(status().isNoContent());
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        setListingStatus(owner, listing, "PAUSED").andExpect(status().isOk());
        assertNotificationCount(match, "SEARCH_ALERT_MATCH", 0);
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        assertNotificationCount(match, "SEARCH_ALERT_MATCH", 0);
    }

    private static UUID createSearchAlert(TestIdentity member, String body) throws Exception {
        return responseId(mvc.perform(post("/api/v1/search-alerts").header(HttpHeaders.AUTHORIZATION, member.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse());
    }

    @Test
    void notificationInboxIsPrivateAndSupportsPaginationReadAndDeletion() throws Exception {
        TestIdentity sender = testIdentity();
        TestIdentity recipient = testIdentity();
        TestIdentity outsider = testIdentity();
        UUID conversation = createMessagingFixture(sender, recipient);
        mvc.perform(sendMessage(sender, conversation, "Contenu privé un")).andExpect(status().isCreated());
        mvc.perform(sendMessage(sender, conversation, "Contenu privé deux")).andExpect(status().isCreated());
        String base = "/api/v1/notifications";
        mvc.perform(get(base)).andExpect(status().isUnauthorized());
        mvc.perform(get(base).param("size", "101").header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(base + "/unread-count").header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(2));
        var first = mvc.perform(get(base).param("size", "1").param("recipientId", outsider.id().toString())
                        .header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].type").value("MESSAGE_RECEIVED"))
                .andExpect(jsonPath("$.items[0].targetUrl").value("/messages/" + conversation))
                .andExpect(jsonPath("$.items[0].recipientId").doesNotExist())
                .andExpect(jsonPath("$.items[0].message").value("Vous avez reçu un message privé."))
                .andReturn().getResponse();
        var mapper = context.getBean(tools.jackson.databind.json.JsonMapper.class);
        var id = UUID.fromString(mapper.readTree(first.getContentAsByteArray()).path("items").get(0).path("id").asText());
        mvc.perform(get(base).param("size", "1").param("page", "1").header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(org.hamcrest.Matchers.not(id.toString())));
        mvc.perform(patch(base + "/{id}/read", id).header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(base).header(HttpHeaders.AUTHORIZATION, outsider.bearer())).andExpect(status().isNoContent());
        mvc.perform(get(base + "/unread-count").header(HttpHeaders.AUTHORIZATION, sender.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(patch(base + "/{id}/read", id).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.read").value(true));
        }
        mvc.perform(get(base + "/unread-count").header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(patch(base + "/read-all").header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get(base + "/unread-count").header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        mvc.perform(delete(base + "/{id}", id).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete(base).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, recipient.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
    }

    private static void assertNotificationCount(TestIdentity user, String type, long expected) throws Exception {
        var response = mvc.perform(get("/api/v1/notifications").param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, user.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse();
        var items = context.getBean(JsonMapper.class).readTree(response.getContentAsByteArray()).path("items");
        long matching = 0;
        for (var item : items) {
            if (type.equals(item.path("type").asText())) matching++;
        }
        assertEquals(expected, matching, type);
    }

    @Test
    void rolledBackBusinessTransactionDoesNotPersistNotification() throws Exception {
        var member = testIdentity();
        var event = new ma.s7hab.backend.messaging.MessageSentEvent(UUID.randomUUID(), member.id());
        var transaction = new org.springframework.transaction.support.TransactionTemplate(
                context.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        transaction.executeWithoutResult(state -> {
            context.publishEvent(event);
            state.setRollbackOnly();
        });
        mvc.perform(get("/api/v1/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void sendsAndPaginatesMessagesAndTracksTheReadWatermark() throws Exception {
        TestIdentity visitor = testIdentity();
        TestIdentity owner = testIdentity();
        UUID conversation = createMessagingFixture(visitor, owner);
        mvc.perform(readConversation(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lastReadAt").isNotEmpty());
        UUID first = responseId(mvc.perform(sendMessage(visitor, conversation, "First"))
                .andExpect(status().isCreated()).andReturn().getResponse());
        UUID second = responseId(mvc.perform(sendMessage(visitor, conversation, "Second"))
                .andExpect(status().isCreated()).andReturn().getResponse());
        UUID reply = responseId(mvc.perform(sendMessage(owner, conversation, "Reply"))
                .andExpect(status().isCreated()).andReturn().getResponse());

        mvc.perform(history(owner, conversation).param("size", "1").param("page", "0"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.items[0].id").value(reply.toString()))
                .andExpect(jsonPath("$.items[0].senderId").value(owner.id().toString()));
        mvc.perform(history(owner, conversation).param("size", "1").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(second.toString()));
        mvc.perform(history(owner, conversation).param("size", "1").param("page", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(first.toString()));
        mvc.perform(get("/api/v1/conversations").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].lastMessage.preview").value("Reply"))
                .andExpect(jsonPath("$.items[0].lastMessage.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].unreadCount").value(2));
        mvc.perform(readConversation(owner, conversation)).andExpect(status().isOk());
        mvc.perform(conversation(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
        mvc.perform(sendMessage(visitor, conversation, "After the read")).andExpect(status().isCreated());
        mvc.perform(conversation(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
        mvc.perform(conversation(visitor, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));
    }

    @Test
    void inboxPaginatesByActivityAndDoesNotExposeUnrelatedConversations() throws Exception {
        TestIdentity visitor = testIdentity();
        TestIdentity owner = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID earlier = createMessagingFixture(visitor, owner);
        UUID later = createMessagingFixture(visitor, owner);
        createMessagingFixture(stranger, owner);
        mvc.perform(get("/api/v1/conversations").param("size", "1").header(HttpHeaders.AUTHORIZATION, visitor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(later.toString()))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(sendMessage(owner, earlier, "New activity")).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/conversations").param("size", "1").header(HttpHeaders.AUTHORIZATION, visitor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(earlier.toString()));
    }

    @Test
    void onlyParticipantsCanReadOrSendAndOnlyAuthorsCanEditOrDelete() throws Exception {
        TestIdentity visitor = testIdentity();
        TestIdentity owner = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID conversation = createMessagingFixture(visitor, owner);
        UUID message = responseId(mvc.perform(sendMessage(visitor, conversation, "Original"))
                .andExpect(status().isCreated()).andReturn().getResponse());

        mvc.perform(get("/api/v1/conversations")).andExpect(status().isUnauthorized());
        mvc.perform(conversation(stranger, conversation)).andExpect(status().isNotFound());
        mvc.perform(history(stranger, conversation)).andExpect(status().isNotFound());
        mvc.perform(readConversation(stranger, conversation)).andExpect(status().isNotFound());
        mvc.perform(sendMessage(stranger, conversation, "Intrusion")).andExpect(status().isNotFound());
        mvc.perform(editMessage(owner, message, "Unauthorized edit")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/messages/{id}", message).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(editMessage(visitor, message, "Edited")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Edited"));
        mvc.perform(conversation(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lastMessage.preview").value("Edited"))
                .andExpect(jsonPath("$.unreadCount").value(1));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(delete("/api/v1/messages/{id}", message).header(HttpHeaders.AUTHORIZATION, visitor.bearer()))
                    .andExpect(status().isNoContent());
        }
        mvc.perform(editMessage(visitor, message, "Restore")).andExpect(status().isConflict());
        mvc.perform(history(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].content").doesNotExist())
                .andExpect(jsonPath("$.items[0].deletedAt").isNotEmpty());
        mvc.perform(conversation(owner, conversation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lastMessage.deleted").value(true))
                .andExpect(jsonPath("$.lastMessage.preview").doesNotExist())
                .andExpect(jsonPath("$.unreadCount").value(0));
        assertNull(context.getBean(JdbcTemplate.class)
                .queryForObject("SELECT content FROM messages WHERE id = ?", String.class, message));
    }

    @Test
    void validatesMessagesAndRejectsAnUnrelatedSenderInTheDatabase() throws Exception {
        TestIdentity visitor = testIdentity();
        TestIdentity owner = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID conversation = createMessagingFixture(visitor, owner);
        mvc.perform(sendMessage(visitor, conversation, "   ")).andExpect(status().isBadRequest());
        mvc.perform(sendMessage(visitor, conversation, "x".repeat(4001))).andExpect(status().isBadRequest());
        mvc.perform(history(owner, conversation).param("size", "101")).andExpect(status().isBadRequest());
        assertThrows(DataIntegrityViolationException.class, () -> context.getBean(JdbcTemplate.class).update("""
                INSERT INTO messages (id, conversation_id, sender_id, content, created_at, updated_at)
                VALUES (?, ?, ?, 'Invalid sender', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), conversation, stranger.id()));
    }

    @Test
    void simultaneousRequestsCreateOneConversationWithTwoParticipants() throws Exception {
        TestIdentity visitor = testIdentity();
        TestIdentity owner = testIdentity();
        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Callable<MockHttpServletResponse>> requests = List.of(
                    () -> mvc.perform(startConversation(visitor, listing, null)).andReturn().getResponse(),
                    () -> mvc.perform(startConversation(owner, listing, visitor.id())).andReturn().getResponse());
            var results = executor.invokeAll(requests, 15, TimeUnit.SECONDS);
            var first = results.get(0).get();
            var second = results.get(1).get();
            assertEquals(Set.of(200, 201), Set.copyOf(List.of(first.getStatus(), second.getStatus())));
            UUID id = responseId(first);
            assertEquals(id, responseId(second));
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM conversations WHERE listing_id = ?",
                    Integer.class, listing));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM conversation_participants WHERE conversation_id = ?",
                    Integer.class, id));
        }
    }

    private static UUID createMessagingFixture(TestIdentity visitor, TestIdentity owner) throws Exception {
        UUID listing = createListing(owner, "OFFER", "Rabat", "1800");
        setListingStatus(owner, listing, "ACTIVE").andExpect(status().isOk());
        return responseId(mvc.perform(startConversation(visitor, listing, null))
                .andExpect(status().isCreated()).andReturn().getResponse());
    }

    private static MockHttpServletRequestBuilder startConversation(TestIdentity actor, UUID listing, UUID recipient) {
        var payload = context.getBean(JsonMapper.class).createObjectNode().put("listingId", listing.toString());
        if (recipient != null) {
            payload.put("recipientId", recipient.toString());
        }
        return post("/api/v1/conversations").header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString());
    }

    private static MockHttpServletRequestBuilder conversation(TestIdentity actor, UUID id) {
        return get("/api/v1/conversations/{id}", id).header(HttpHeaders.AUTHORIZATION, actor.bearer());
    }

    private static MockHttpServletRequestBuilder history(TestIdentity actor, UUID id) {
        return get("/api/v1/conversations/{id}/messages", id).header(HttpHeaders.AUTHORIZATION, actor.bearer());
    }

    private static MockHttpServletRequestBuilder sendMessage(TestIdentity actor, UUID id, String content) {
        return post("/api/v1/conversations/{id}/messages", id).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(messagePayload(content));
    }

    private static MockHttpServletRequestBuilder editMessage(TestIdentity actor, UUID id, String content) {
        return patch("/api/v1/messages/{id}", id).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(messagePayload(content));
    }

    private static MockHttpServletRequestBuilder readConversation(TestIdentity actor, UUID id) {
        return patch("/api/v1/conversations/{id}/read", id).header(HttpHeaders.AUTHORIZATION, actor.bearer());
    }

    private static String messagePayload(String content) {
        return context.getBean(JsonMapper.class).createObjectNode().put("content", content).toString();
    }

    @Test
    void verificationSubmissionExposesOnlyOwnerMetadataAndKeepsFilePrivate() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID id = submitVerification(owner, "STUDENT_CARD");
        mvc.perform(get("/api/v1/verifications/me").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"));
        mvc.perform(get("/api/v1/verifications/me/{id}", id).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.documentType").value("STUDENT_CARD"))
                .andExpect(jsonPath("$.submittedAt").isNotEmpty())
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andExpect(jsonPath("$.url").doesNotExist());
        mvc.perform(get("/api/v1/verifications/me/{id}", id).header(HttpHeaders.AUTHORIZATION, stranger.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/verifications/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/verifications/{id}/document", id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/verifications/{id}/document", id)
                        .header(HttpHeaders.AUTHORIZATION, owner.bearer())).andExpect(status().isForbidden());
        String key = context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT storage_key FROM verification_documents WHERE id = ?", String.class, id);
        assertTrue(key.matches("[0-9a-f-]{36}\\.png"));
        assertTrue(Files.isRegularFile(verificationStorage.resolve(key)));
        assertFalse(Files.exists(listingStorage.resolve(key)));
    }

    @Test
    void verificationRejectsSpoofedTypesExtensionsAndOversizedDocuments() throws Exception {
        TestIdentity owner = testIdentity();
        byte[] png = smallPng();
        for (var invalid : List.of(
                new MockMultipartFile("file", "scan.pdf", "application/pdf", png),
                new MockMultipartFile("file", "scan.jpg", "image/jpeg", png),
                new MockMultipartFile("file", "scan.png", "image/jpeg", png),
                new MockMultipartFile("file", "scan.png", "image/png", new byte[] {1, 2, 3}))) {
            mvc.perform(verificationUpload(owner, "STUDENT_CARD", invalid)).andExpect(status().isUnsupportedMediaType());
        }
        mvc.perform(verificationUpload(owner, "IDENTITY_DOCUMENT", new MockMultipartFile("file", "scan.png", "image/png", png)))
                .andExpect(status().isBadRequest());
        mvc.perform(verificationUpload(owner, "STUDENT_CARD",
                        new MockMultipartFile("file", "scan.png", "image/png", new byte[1025])))
                .andExpect(status().is(413));
        mvc.perform(get("/api/v1/verifications/me").header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void verificationRejectionAllowsResubmissionAndRetainsTheAuditTrail() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity admin = verificationAdmin();
        UUID first = submitVerification(owner, "STUDENT_CARD");
        mvc.perform(verificationUpload(owner, "EMPLOYMENT_PROOF", verificationScan()))
                .andExpect(status().isConflict());
        mvc.perform(rejectVerification(admin, first, " too short "))
                .andExpect(status().isBadRequest());
        assertNotificationCount(owner, "VERIFICATION_REJECTED", 0);
        String reason = "The student card expiry date cannot be read.";
        mvc.perform(rejectVerification(admin, first, reason)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value(reason))
                .andExpect(jsonPath("$.reviewedBy").value(admin.id().toString()))
                .andExpect(jsonPath("$.reviewedAt").isNotEmpty());
        mvc.perform(approveVerification(admin, first)).andExpect(status().isConflict());
        assertNotificationCount(owner, "VERIFICATION_REJECTED", 1);
        assertNotificationCount(admin, "VERIFICATION_REJECTED", 0);
        UUID second = submitVerification(owner, "STUDENT_CARD");
        assertNotEquals(first, second);
        mvc.perform(get("/api/v1/verifications/me/{id}", first).header(HttpHeaders.AUTHORIZATION, owner.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rejectionReason").value(reason));
        assertEquals(admin.id(), context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT reviewed_by FROM verification_documents WHERE id = ?", UUID.class, first));
    }

    @Test
    void verificationAdminCanDownloadAndApproveButCannotReviewTheirOwnDocument() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity admin = verificationAdmin();
        UUID id = submitVerification(owner, "EMPLOYMENT_PROOF");
        UUID ownId = submitVerification(admin, "INTERNSHIP_CONTRACT");
        mvc.perform(approveVerification(owner, id)).andExpect(status().isForbidden());
        mvc.perform(approveVerification(admin, ownId)).andExpect(status().isForbidden());
        String key = context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT storage_key FROM verification_documents WHERE id = ?", String.class, id);
        mvc.perform(get("/api/v1/admin/verifications/{id}/document", id)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"verification-" + id + ".png\""))
                .andExpect(content().bytes(Files.readAllBytes(verificationStorage.resolve(key))));

        mvc.perform(get("/api/v1/users/{id}/verification-status", owner.id()))
                .andExpect(status().isOk()).andExpect(content().json("{\"verified\":false}", org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(approveVerification(admin, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedBy").value(admin.id().toString()))
                .andExpect(jsonPath("$.reviewedAt").isNotEmpty())
                .andExpect(jsonPath("$.rejectionReason").doesNotExist());
        mvc.perform(get("/api/v1/users/{id}/verification-status", owner.id()))
                .andExpect(status().isOk()).andExpect(content().json("{\"verified\":true}", org.springframework.test.json.JsonCompareMode.STRICT));
        assertNotificationCount(owner, "VERIFICATION_APPROVED", 1);
        assertNotificationCount(admin, "VERIFICATION_APPROVED", 0);
        mvc.perform(verificationUpload(owner, "EMPLOYMENT_PROOF", verificationScan()))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/admin/verifications")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .param("status", "APPROVED").param("documentType", "EMPLOYMENT_PROOF").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id=='" + id + "')].reviewedBy").value(
                        org.hamcrest.Matchers.contains(admin.id().toString())));
        mvc.perform(get("/api/v1/admin/verifications").header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .param("status", "INVALID")).andExpect(status().isBadRequest());

        context.getBean(JdbcTemplate.class).update("DELETE FROM user_roles WHERE user_id = ?", admin.id());
        mvc.perform(get("/api/v1/admin/verifications/{id}/document", id)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())).andExpect(status().isForbidden());
    }

    @Test
    void concurrentVerificationReviewsOnlyRecordOneDecision() throws Exception {
        TestIdentity owner = testIdentity();
        TestIdentity firstAdmin = verificationAdmin();
        TestIdentity secondAdmin = verificationAdmin();
        UUID id = submitVerification(owner, "INTERNSHIP_CONTRACT");
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Callable<Integer>> reviews = List.of(
                    () -> mvc.perform(approveVerification(firstAdmin, id)).andReturn().getResponse().getStatus(),
                    () -> mvc.perform(rejectVerification(secondAdmin, id, "The scan is unreadable.")).andReturn().getResponse().getStatus());
            var results = executor.invokeAll(reviews, 15, TimeUnit.SECONDS);
            assertEquals(Set.of(200, 409), Set.copyOf(List.of(results.get(0).get(), results.get(1).get())));
            UUID reviewer = context.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT reviewed_by FROM verification_documents WHERE id = ?", UUID.class, id);
            assertEquals(results.get(0).get() == 200 ? firstAdmin.id() : secondAdmin.id(), reviewer);
        }
    }

    private static TestIdentity verificationAdmin() {
        TestIdentity account = testIdentity();
        context.getBean(JdbcTemplate.class).update(
                "INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE name = 'ADMIN'", account.id());
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("s7hab-ma").audience(List.of("s7hab-api"))
                .subject(account.id().toString()).issuedAt(now).expiresAt(now.plusSeconds(120))
                .claim("roles", List.of("ADMIN")).build();
        String token = context.getBean(JwtEncoder.class)
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new TestIdentity(account.id(), "Bearer " + token);
    }

    private static UUID submitVerification(TestIdentity identity, String type) throws Exception {
        return responseId(mvc.perform(verificationUpload(identity, type, verificationScan()))
                .andExpect(status().isCreated()).andReturn().getResponse());
    }

    private static MockMultipartFile verificationScan() throws Exception {
        return new MockMultipartFile("file", "../../private-name.png", "image/png", smallPng());
    }

    private static RequestBuilder verificationUpload(TestIdentity identity, String type, MockMultipartFile image) {
        return multipart("/api/v1/verifications/documents").file(image).param("documentType", type)
                .header(HttpHeaders.AUTHORIZATION, identity.bearer());
    }

    private static MockHttpServletRequestBuilder approveVerification(TestIdentity admin, UUID id) {
        return patch("/api/v1/admin/verifications/{id}/approve", id).header(HttpHeaders.AUTHORIZATION, admin.bearer());
    }

    private static MockHttpServletRequestBuilder rejectVerification(TestIdentity admin, UUID id, String reason) {
        return patch("/api/v1/admin/verifications/{id}/reject", id).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(context.getBean(JsonMapper.class).createObjectNode().put("reason", reason).toString());
    }

    @Test
    void roommateExperienceRequiresBothParticipantsToAcceptAndComplete() throws Exception {
        TestIdentity first = testIdentity();
        TestIdentity second = testIdentity();
        TestIdentity outsider = testIdentity();
        UUID listing = createListing(second, "OFFER", "Rabat", "1500");
        setListingStatus(second, listing, "ACTIVE").andExpect(status().isOk());
        UUID experience = responseId(mvc.perform(proposeExperience(first, second.id(), listing,
                        LocalDate.parse("2025-01-01"), LocalDate.parse("2025-02-01")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.listingId").value(listing.toString()))
                .andExpect(jsonPath("$.status").value("PENDING_CONFIRMATION")).andReturn().getResponse());
        mvc.perform(get("/api/v1/roommate-experiences").header(HttpHeaders.AUTHORIZATION, second.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(experience.toString()));
        mvc.perform(experienceAction(outsider, experience, "confirm")).andExpect(status().isNotFound());
        mvc.perform(experienceAction(first, experience, "confirm")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_CONFIRMATION"));
        mvc.perform(experienceAction(first, experience, "complete")).andExpect(status().isConflict());
        mvc.perform(experienceAction(second, experience, "confirm")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.firstConfirmedAt").isNotEmpty())
                .andExpect(jsonPath("$.secondConfirmedAt").isNotEmpty());
        mvc.perform(experienceAction(first, experience, "complete")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(submitReview(first, second.id(), experience, "5", "Still ineligible"))
                .andExpect(status().isConflict());
        mvc.perform(experienceAction(second, experience, "complete")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.firstCompletedAt").isNotEmpty())
                .andExpect(jsonPath("$.secondCompletedAt").isNotEmpty());
        mvc.perform(experienceAction(first, experience, "cancel")).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/listings/{id}", listing).header(HttpHeaders.AUTHORIZATION, second.bearer()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/roommate-experiences/{id}", experience).header(HttpHeaders.AUTHORIZATION, first.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.listingId").doesNotExist());
    }

    @Test
    void conversationAloneSelfReviewsAndDuplicateReviewsAreRejected() throws Exception {
        TestIdentity author = testIdentity();
        TestIdentity target = testIdentity();
        TestIdentity outsider = testIdentity();
        UUID conversation = createMessagingFixture(author, target);
        mvc.perform(sendMessage(author, conversation, "We are only exchanging messages.")).andExpect(status().isCreated());
        mvc.perform(submitReview(author, target.id(), conversation, "5", "Not an experience"))
                .andExpect(status().isNotFound());

        UUID experience = completedExperience(author, target);
        mvc.perform(submitReview(author, author.id(), experience, "5", "Self review"))
                .andExpect(status().isBadRequest());
        mvc.perform(submitReview(author, outsider.id(), experience, "5", "Wrong participant"))
                .andExpect(status().isConflict());
        mvc.perform(submitReview(outsider, target.id(), experience, "5", "Not a participant"))
                .andExpect(status().isNotFound());
        for (String invalid : List.of("0", "6", "3.5", "null")) {
            mvc.perform(submitReview(author, target.id(), experience, invalid, "Invalid rating"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(submitReview(author, target.id(), experience, "5", "Respectful roommate"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(submitReview(author, target.id(), experience, "4", "Duplicate"))
                .andExpect(status().isConflict());
        mvc.perform(submitReview(target, author.id(), experience, "4", "Independent reciprocal review"))
                .andExpect(status().isCreated());
    }

    @Test
    void futureAndCancelledExperiencesCannotBecomeEligible() throws Exception {
        TestIdentity first = testIdentity();
        TestIdentity second = testIdentity();
        LocalDate future = LocalDate.now(java.time.Clock.systemUTC()).plusDays(30);
        UUID id = responseId(mvc.perform(proposeExperience(first, second.id(), null, future, future.plusDays(14)))
                .andExpect(status().isCreated()).andReturn().getResponse());
        mvc.perform(proposeExperience(second, first.id(), null, future.plusDays(1), future.plusDays(2)))
                .andExpect(status().isConflict());
        mvc.perform(experienceAction(second, id, "confirm")).andExpect(status().isOk());
        mvc.perform(experienceAction(first, id, "complete")).andExpect(status().isConflict());
        mvc.perform(experienceAction(second, id, "cancel")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(experienceAction(first, id, "confirm")).andExpect(status().isConflict());
        mvc.perform(submitReview(first, second.id(), id, "4", "Ineligible")).andExpect(status().isConflict());
    }

    @Test
    void reviewEditsAreAuthorOnlyAndPublishedEditsReturnToModeration() throws Exception {
        TestIdentity author = testIdentity();
        TestIdentity target = testIdentity();
        TestIdentity admin = verificationAdmin();
        UUID review = createPendingReview(author, target, "5");
        mvc.perform(editReview(target, review, "{\"comment\":\"Someone else's review\"}")).andExpect(status().isNotFound());
        mvc.perform(editReview(author, review, "{\"status\":\"PUBLISHED\"}")).andExpect(status().isBadRequest());
        mvc.perform(editReview(author, review, "{\"rating\":4}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rating").value(4));
        mvc.perform(moderateReview(admin, review, "PUBLISHED")).andExpect(status().isOk());
        mvc.perform(editReview(author, review, "{\"rating\":4}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        mvc.perform(editReview(author, review, "{\"comment\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.comment").doesNotExist());
        mvc.perform(get("/api/v1/users/{id}/reviews", target.id()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.summary.totalPublishedReviews").value(0));
        mvc.perform(get("/api/v1/users/me/reviews").header(HttpHeaders.AUTHORIZATION, author.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(review.toString()));
        mvc.perform(get("/api/v1/users/me/reviews")).andExpect(status().isUnauthorized());
    }

    @Test
    void publicReviewSummaryAggregatesOnlyPublishedRatingsAcrossPages() throws Exception {
        TestIdentity target = testIdentity();
        TestIdentity admin = verificationAdmin();
        UUID five = createPendingReview(testIdentity(), target, "5");
        UUID two = createPendingReview(testIdentity(), target, "2");
        UUID one = createPendingReview(testIdentity(), target, "1");
        createPendingReview(testIdentity(), target, "4");
        assertNotificationCount(target, "NEW_REVIEW", 0);
        mvc.perform(moderateReview(admin, five, "PUBLISHED")).andExpect(status().isOk());
        mvc.perform(moderateReview(admin, two, "PUBLISHED")).andExpect(status().isOk());
        mvc.perform(moderateReview(admin, one, "HIDDEN")).andExpect(status().isOk());
        assertNotificationCount(target, "NEW_REVIEW", 2);
        mvc.perform(get("/api/v1/users/{id}/reviews", target.id()).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviews.totalElements").value(2))
                .andExpect(jsonPath("$.reviews.items.length()").value(1))
                .andExpect(jsonPath("$.reviews.items[0].experienceId").doesNotExist())
                .andExpect(jsonPath("$.reviews.items[0].reviewerId").doesNotExist())
                .andExpect(jsonPath("$.summary.averageRating").value(3.5))
                .andExpect(jsonPath("$.summary.totalPublishedReviews").value(2))
                .andExpect(jsonPath("$.summary.distribution['1']").value(0))
                .andExpect(jsonPath("$.summary.distribution['2']").value(1))
                .andExpect(jsonPath("$.summary.distribution['3']").value(0))
                .andExpect(jsonPath("$.summary.distribution['4']").value(0))
                .andExpect(jsonPath("$.summary.distribution['5']").value(1));
    }

    @Test
    void reportsAreAdminOnlyAndHidingRecordsTheDecisionAndResolvesReports() throws Exception {
        TestIdentity author = testIdentity();
        TestIdentity target = testIdentity();
        TestIdentity admin = verificationAdmin();
        UUID review = createPendingReview(author, target, "5");
        mvc.perform(moderateReview(target, review, "PUBLISHED")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/reviews").param("status", "PENDING")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id=='" + review + "')].status").value(
                        org.hamcrest.Matchers.contains("PENDING")));
        mvc.perform(moderateReview(admin, review, "PUBLISHED")).andExpect(status().isOk());

        String payload = "{\"reason\":\"HARASSMENT\",\"details\":\"Inappropriate content\"}";
        mvc.perform(post("/api/v1/reviews/{id}/report", review).header(HttpHeaders.AUTHORIZATION, target.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"));
        mvc.perform(post("/api/v1/reviews/{id}/report", review).header(HttpHeaders.AUTHORIZATION, target.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/admin/reviews/reports").header(HttpHeaders.AUTHORIZATION, author.bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/reviews/reports").param("status", "OPEN")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.reviewId=='" + review + "')].reason").value(
                        org.hamcrest.Matchers.contains("HARASSMENT")));
        mvc.perform(moderateReview(admin, review, "PUBLISHED")).andExpect(status().isOk())
                .andExpect(jsonPath("$.decision").value("PUBLISHED"))
                .andExpect(jsonPath("$.resolvedReports").value(1));
        mvc.perform(moderateReview(admin, review, "PUBLISHED")).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/users/{id}/reviews", target.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.totalPublishedReviews").value(1));

        TestIdentity secondReporter = testIdentity();
        mvc.perform(post("/api/v1/reviews/{id}/report", review).header(HttpHeaders.AUTHORIZATION, secondReporter.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated());
        UUID action = responseId(mvc.perform(moderateReview(admin, review, "HIDDEN")).andExpect(status().isOk())
                .andExpect(jsonPath("$.previousStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.decision").value("HIDDEN"))
                .andExpect(jsonPath("$.administratorId").value(admin.id().toString()))
                .andExpect(jsonPath("$.resolvedReports").value(1)).andReturn().getResponse());
        assertEquals(action, context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT resolution_id FROM review_reports WHERE review_id = ? AND reporting_user_id = ?",
                UUID.class, review, secondReporter.id()));
        assertEquals(3, context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT COUNT(*) FROM review_moderation_actions WHERE review_id = ?", Integer.class, review));
        mvc.perform(get("/api/v1/users/{id}/reviews", target.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews.items").isEmpty()).andExpect(jsonPath("$.summary.totalPublishedReviews").value(0));
        mvc.perform(editReview(author, review, "{\"rating\":4}")).andExpect(status().isConflict());
    }

    private static UUID completedExperience(TestIdentity first, TestIdentity second) throws Exception {
        UUID id = responseId(mvc.perform(proposeExperience(first, second.id(), null,
                        LocalDate.parse("2025-01-01"), LocalDate.parse("2025-02-01")))
                .andExpect(status().isCreated()).andReturn().getResponse());
        mvc.perform(experienceAction(second, id, "confirm")).andExpect(status().isOk());
        mvc.perform(experienceAction(first, id, "complete")).andExpect(status().isOk());
        mvc.perform(experienceAction(second, id, "complete")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        return id;
    }

    private static UUID createPendingReview(TestIdentity author, TestIdentity target, String rating) throws Exception {
        return responseId(mvc.perform(submitReview(author, target.id(), completedExperience(author, target), rating,
                        "The experience is complete.")).andExpect(status().isCreated()).andReturn().getResponse());
    }

    private static MockHttpServletRequestBuilder proposeExperience(TestIdentity actor, UUID participant, UUID listing,
                                                                   LocalDate start, LocalDate end) {
        var json = context.getBean(JsonMapper.class).createObjectNode().put("participantId", participant.toString())
                .put("startDate", start.toString()).put("endDate", end.toString());
        if (listing != null) {
            json.put("listingId", listing.toString());
        }
        return post("/api/v1/roommate-experiences").header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(json.toString());
    }

    private static MockHttpServletRequestBuilder experienceAction(TestIdentity actor, UUID id, String action) {
        return patch("/api/v1/roommate-experiences/{id}/" + action, id).header(HttpHeaders.AUTHORIZATION, actor.bearer());
    }

    private static MockHttpServletRequestBuilder submitReview(TestIdentity actor, UUID target, UUID experience,
                                                              String rating, String comment) {
        var mapper = context.getBean(JsonMapper.class);
        var payload = mapper.createObjectNode().put("experienceId", experience.toString()).put("comment", comment);
        payload.set("rating", mapper.readTree(rating));
        return post("/api/v1/users/{id}/reviews", target).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString());
    }

    private static MockHttpServletRequestBuilder editReview(TestIdentity actor, UUID id, String payload) {
        return patch("/api/v1/reviews/{id}", id).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload);
    }

    private static MockHttpServletRequestBuilder moderateReview(TestIdentity admin, UUID id, String status) {
        var payload = context.getBean(JsonMapper.class).createObjectNode().put("status", status)
                .put("reason", "Decision recorded after reading the review.");
        return patch("/api/v1/admin/reviews/{id}/moderate", id).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString());
    }

    @Test
    void householdMembershipRequiresAnAdminAndRetainsFormerMembers() throws Exception {
        TestIdentity admin = testIdentity();
        TestIdentity member = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID household = createHousehold(admin);
        mvc.perform(get("/api/v1/households")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/households").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(household.toString()))
                .andExpect(jsonPath("$.items[0].myRole").value("ADMIN"));
        mvc.perform(get("/api/v1/households/{id}/members", household).header(HttpHeaders.AUTHORIZATION, stranger.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(addHouseholdMember(stranger, household, stranger, "MEMBER")).andExpect(status().isNotFound());
        UUID added = responseId(mvc.perform(addHouseholdMember(admin, household, member, null))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("MEMBER")).andReturn().getResponse());
        mvc.perform(addHouseholdMember(admin, household, member, "ADMIN")).andExpect(status().isConflict());
        mvc.perform(addHouseholdMember(member, household, stranger, "MEMBER")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/households/{id}/members/{memberId}", household, added)
                        .header(HttpHeaders.AUTHORIZATION, member.bearer())).andExpect(status().isForbidden());
        mvc.perform(leaveHousehold(admin, household)).andExpect(status().isConflict());
        mvc.perform(leaveHousehold(member, household)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/households").header(HttpHeaders.AUTHORIZATION, member.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/v1/households/{id}/members", household).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[1].status").value("LEFT"));
        mvc.perform(addHouseholdMember(admin, household, member, null)).andExpect(status().isConflict());

        UUID secondAdmin = responseId(mvc.perform(addHouseholdMember(admin, household, stranger, "ADMIN"))
                .andExpect(status().isCreated()).andReturn().getResponse());
        mvc.perform(delete("/api/v1/households/{id}/members/{memberId}", household, secondAdmin)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())).andExpect(status().isNoContent());
    }

    @Test
    void equalSplitsAllocateRemainderByMembershipIdAndIncludePayersOwnShare() throws Exception {
        TestIdentity payer = testIdentity();
        UUID household = createHousehold(payer);
        UUID own = ownMembership(payer, household);
        UUID second = addHouseholdMember(payer, household, testIdentity());
        UUID third = addHouseholdMember(payer, household, testIdentity());
        var ids = java.util.stream.Stream.of(own, second, third).map(UUID::toString).sorted().toList();
        var response = mvc.perform(createExpense(payer, household,
                        equalExpense("10.00", LocalDate.parse("2025-02-01"), UUID.fromString(ids.get(2)),
                                UUID.fromString(ids.get(0)), UUID.fromString(ids.get(1)))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.currency").value("MAD"))
                .andExpect(jsonPath("$.paidBy").value(payer.id().toString()))
                .andExpect(jsonPath("$.shares[0].memberId").value(ids.getFirst()))
                .andExpect(jsonPath("$.shares[0].shareAmount").value(3.34))
                .andExpect(jsonPath("$.shares[1].shareAmount").value(3.33))
                .andExpect(jsonPath("$.shares[2].shareAmount").value(3.33)).andReturn().getResponse();
        UUID expense = responseId(response);
        var jdbc = context.getBean(JdbcTemplate.class);
        assertEquals(new BigDecimal("10.00"), jdbc.queryForObject(
                "SELECT SUM(share_amount) FROM expense_shares WHERE expense_id = ?", BigDecimal.class, expense));
        assertEquals(0, jdbc.queryForObject("SELECT share_amount - settled_amount FROM expense_shares "
                + "WHERE expense_id = ? AND member_id = ?", BigDecimal.class, expense, own).signum());
    }

    @Test
    void expensesEnforceExactCustomSharesAndPayerOnlyEditsAndDeletes() throws Exception {
        TestIdentity admin = testIdentity();
        TestIdentity payer = testIdentity();
        TestIdentity outsider = testIdentity();
        UUID household = createHousehold(admin);
        UUID creditor = ownMembership(admin, household);
        UUID payerMember = addHouseholdMember(admin, household, payer);
        UUID otherHousehold = createHousehold(outsider);
        UUID outsiderMember = ownMembership(outsider, otherHousehold);
        LocalDate date = LocalDate.parse("2025-03-01");
        String valid = customExpense("75.50", date, creditor, "30.50", payerMember, "45.00");
        mvc.perform(createExpense(outsider, household, valid)).andExpect(status().isNotFound());
        mvc.perform(createExpense(payer, household, customExpense("75.50", date, creditor, "30.00", payerMember, "45.00")))
                .andExpect(status().isBadRequest());
        mvc.perform(createExpense(payer, household, customExpense("75.50", date, creditor, "30.501", payerMember, "44.999")))
                .andExpect(status().isBadRequest());
        mvc.perform(createExpense(payer, household, customExpense("75.50", date, creditor, "30.50", outsiderMember, "45.00")))
                .andExpect(status().isBadRequest());
        mvc.perform(createExpense(payer, household, equalExpense("75.50", date, creditor, creditor)))
                .andExpect(status().isBadRequest());
        mvc.perform(createExpense(payer, household, equalExpense("0.00", date, creditor)))
                .andExpect(status().isBadRequest());
        UUID expense = responseId(mvc.perform(createExpense(payer, household, valid))
                .andExpect(status().isCreated()).andReturn().getResponse());
        mvc.perform(get("/api/v1/households/{id}/expenses", household).param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(expense.toString()));
        mvc.perform(get("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Expense not found."));
        mvc.perform(get("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shares.length()").value(2));
        String replacement = equalExpense("80.00", date, creditor);
        mvc.perform(updateExpense(admin, expense, replacement)).andExpect(status().isForbidden());
        mvc.perform(deleteExpense(admin, expense)).andExpect(status().isForbidden());
        mvc.perform(updateExpense(payer, expense, customExpense("75.50", date, creditor, "10.00")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(75.50))
                .andExpect(jsonPath("$.shares.length()").value(2));
        mvc.perform(updateExpense(payer, expense, replacement)).andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(80)).andExpect(jsonPath("$.shares.length()").value(1));
        mvc.perform(get("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, payer.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shares[0].shareAmount").value(80));
        mvc.perform(deleteExpense(payer, expense)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, payer.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void householdBalancesAreZeroSumAndRepaymentsCountExactlyOnce() throws Exception {
        TestIdentity alice = testIdentity();
        TestIdentity badr = testIdentity();
        TestIdentity chafik = testIdentity();
        UUID household = createHousehold(alice);
        UUID aliceMember = ownMembership(alice, household);
        UUID badrMember = addHouseholdMember(alice, household, badr);
        UUID chafikMember = addHouseholdMember(alice, household, chafik);
        assertBalances(alice, household, java.util.Map.of(alice.id(), "0", badr.id(), "0", chafik.id(), "0"));
        LocalDate date = LocalDate.parse("2025-04-01");
        mvc.perform(createExpense(alice, household, customExpense("100.00", date, aliceMember, "40.00", badrMember, "60.00")))
                .andExpect(status().isCreated());
        assertNotificationCount(alice, "NEW_EXPENSE", 0);
        assertNotificationCount(badr, "NEW_EXPENSE", 1);
        assertNotificationCount(chafik, "NEW_EXPENSE", 0);
        mvc.perform(createExpense(badr, household,
                        customExpense("50.00", date, aliceMember, "20.00", badrMember, "10.00", chafikMember, "20.00")))
                .andExpect(status().isCreated());
        assertBalances(alice, household, java.util.Map.of(alice.id(), "40", badr.id(), "-20", chafik.id(), "-20"));
        mvc.perform(recordSettlement(badr, household, alice.id(), "30.00", date)).andExpect(status().isCreated());
        assertNotificationCount(alice, "NEW_EXPENSE", 1);
        assertNotificationCount(chafik, "NEW_EXPENSE", 1);
        assertNotificationCount(alice, "EXPENSE_SETTLEMENT", 1);
        assertNotificationCount(badr, "EXPENSE_SETTLEMENT", 0);
        assertBalances(alice, household, java.util.Map.of(alice.id(), "10", badr.id(), "10", chafik.id(), "-20"));
        mvc.perform(get("/api/v1/households/{id}/balances", household)
                        .header(HttpHeaders.AUTHORIZATION, testIdentity().bearer())).andExpect(status().isNotFound());
    }

    @Test
    void repaymentsAreAuditedAllocatedOldestFirstAndProtectExpensesAndDepartures() throws Exception {
        TestIdentity creditor = testIdentity();
        TestIdentity debtor = testIdentity();
        TestIdentity stranger = testIdentity();
        UUID household = createHousehold(creditor);
        UUID memberId = addHouseholdMember(creditor, household, debtor);
        LocalDate date = LocalDate.parse("2025-05-01");
        String earlier = equalExpense("15.00", date, memberId);
        String later = equalExpense("20.00", date.plusDays(1), memberId);
        UUID first = responseId(mvc.perform(createExpense(creditor, household, earlier)).andExpect(status().isCreated())
                .andReturn().getResponse());
        UUID second = responseId(mvc.perform(createExpense(creditor, household, later)).andExpect(status().isCreated())
                .andReturn().getResponse());
        mvc.perform(leaveHousehold(debtor, household)).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/households/{id}/members/{memberId}", household, memberId)
                        .header(HttpHeaders.AUTHORIZATION, creditor.bearer())).andExpect(status().isConflict());
        mvc.perform(recordSettlement(debtor, household, stranger.id(), "1.00", date)).andExpect(status().isNotFound());
        mvc.perform(recordSettlement(debtor, household, debtor.id(), "1.00", date)).andExpect(status().isBadRequest());
        mvc.perform(recordSettlement(stranger, household, creditor.id(), "1.00", date)).andExpect(status().isNotFound());
        mvc.perform(recordSettlement(creditor, household, debtor.id(), "1.00", date)).andExpect(status().isConflict());
        mvc.perform(recordSettlement(debtor, household, creditor.id(), "20.00", date)).andExpect(status().isConflict());
        mvc.perform(recordSettlement(debtor, household, creditor.id(), "36.00", date.plusDays(1)))
                .andExpect(status().isConflict());
        mvc.perform(recordSettlement(debtor, household, creditor.id(), "0.00", date.plusDays(1)))
                .andExpect(status().isBadRequest());
        String onBehalf = String.format("{\"receiverId\":\"%s\",\"payerId\":\"%s\",\"amount\":1,\"settlementDate\":\"%s\"}",
                creditor.id(), stranger.id(), date);
        mvc.perform(post("/api/v1/households/{id}/settlements", household).header(HttpHeaders.AUTHORIZATION, debtor.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(onBehalf)).andExpect(status().isBadRequest());
        mvc.perform(recordSettlement(debtor, household, creditor.id(), "20.00", date.plusDays(1)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.payerId").value(debtor.id().toString()));
        mvc.perform(get("/api/v1/expenses/{id}", first).header(HttpHeaders.AUTHORIZATION, creditor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shares[0].settledAmount").value(15));
        mvc.perform(get("/api/v1/expenses/{id}", second).header(HttpHeaders.AUTHORIZATION, creditor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.shares[0].settledAmount").value(5));
        mvc.perform(updateExpense(creditor, second, later)).andExpect(status().isConflict());
        mvc.perform(deleteExpense(creditor, first)).andExpect(status().isConflict());
        mvc.perform(recordSettlement(debtor, household, creditor.id(), "15.00", date.plusDays(1)))
                .andExpect(status().isCreated());
        mvc.perform(leaveHousehold(debtor, household)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/households/{id}/settlements", household).header(HttpHeaders.AUTHORIZATION, creditor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/households/{id}/settlements", household).header(HttpHeaders.AUTHORIZATION, debtor.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void concurrentRepaymentsCannotOverpayTheSameDebt() throws Exception {
        TestIdentity creditor = testIdentity();
        TestIdentity debtor = testIdentity();
        UUID household = createHousehold(creditor);
        UUID memberId = addHouseholdMember(creditor, household, debtor);
        LocalDate date = LocalDate.parse("2025-06-01");
        mvc.perform(createExpense(creditor, household, equalExpense("100.00", date, memberId)))
                .andExpect(status().isCreated());

        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(2);
            Callable<Integer> repay = () -> {
                start.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return mvc.perform(recordSettlement(debtor, household, creditor.id(), "60.00", date))
                        .andReturn().getResponse().getStatus();
            };
            var attempts = executor.invokeAll(List.of(repay, repay), 15, TimeUnit.SECONDS);
            assertEquals(Set.of(201, 409), Set.copyOf(List.of(attempts.get(0).get(), attempts.get(1).get())));
        }
        mvc.perform(get("/api/v1/households/{id}/settlements", household).header(HttpHeaders.AUTHORIZATION, creditor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        assertBalances(creditor, household, java.util.Map.of(creditor.id(), "40", debtor.id(), "-40"));
    }

    @Test
    void householdSchemaRejectsDuplicateMembershipAndCrossHouseholdShares() throws Exception {
        TestIdentity first = testIdentity();
        TestIdentity second = testIdentity();
        UUID household = createHousehold(first);
        UUID otherHousehold = createHousehold(second);
        UUID otherMember = ownMembership(second, otherHousehold);
        UUID member = ownMembership(first, household);
        UUID expense = responseId(mvc.perform(createExpense(first, household,
                        equalExpense("1.00", LocalDate.parse("2025-07-01"), member)))
                .andExpect(status().isCreated()).andReturn().getResponse());
        var jdbc = context.getBean(JdbcTemplate.class);
        assertThrows(DuplicateKeyException.class, () -> jdbc.update("""
                INSERT INTO household_members (id, household_id, user_id, role, status, joined_at)
                VALUES (?, ?, ?, 'MEMBER', 'ACTIVE', CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), household, first.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO expense_shares
                    (id, household_id, expense_id, member_id, share_amount, settled_amount, created_at, updated_at)
                VALUES (?, ?, ?, ?, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), household, expense, otherMember));
    }

    private static UUID createHousehold(TestIdentity actor) throws Exception {
        return responseId(mvc.perform(post("/api/v1/households").header(HttpHeaders.AUTHORIZATION, actor.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Colocation Rabat\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.myRole").value("ADMIN")).andReturn().getResponse());
    }

    private static UUID ownMembership(TestIdentity creator, UUID household) throws Exception {
        var response = mvc.perform(get("/api/v1/households/{id}/members", household)
                        .header(HttpHeaders.AUTHORIZATION, creator.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse();
        return UUID.fromString(context.getBean(JsonMapper.class).readTree(response.getContentAsByteArray())
                .get("items").get(0).get("id").asString());
    }

    private static UUID addHouseholdMember(TestIdentity admin, UUID household, TestIdentity member) throws Exception {
        return responseId(mvc.perform(addHouseholdMember(admin, household, member, null)).andExpect(status().isCreated())
                .andReturn().getResponse());
    }

    private static MockHttpServletRequestBuilder addHouseholdMember(TestIdentity actor, UUID household, TestIdentity added,
                                                                    String role) {
        var payload = context.getBean(JsonMapper.class).createObjectNode().put("userId", added.id().toString());
        if (role != null) {
            payload.put("role", role);
        }
        return post("/api/v1/households/{id}/members", household).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString());
    }

    private static MockHttpServletRequestBuilder leaveHousehold(TestIdentity actor, UUID household) {
        return delete("/api/v1/households/{id}/members/me", household).header(HttpHeaders.AUTHORIZATION, actor.bearer());
    }

    private static String equalExpense(String amount, LocalDate date, UUID... members) {
        var payload = context.getBean(JsonMapper.class).createObjectNode().put("title", "Household bill")
                .put("category", "ELECTRICITY").put("expenseDate", date.toString())
                .put("amount", new BigDecimal(amount)).put("splitType", "EQUAL");
        var ids = payload.putArray("memberIds");
        for (UUID member : members) {
            ids.add(member.toString());
        }
        return payload.toString();
    }

    private static String customExpense(String amount, LocalDate date, Object... membersAndAmounts) {
        var payload = context.getBean(JsonMapper.class).createObjectNode().put("title", "Household bill")
                .put("category", "GROCERIES").put("expenseDate", date.toString())
                .put("amount", new BigDecimal(amount)).put("splitType", "CUSTOM");
        var shares = payload.putArray("shares");
        for (int i = 0; i < membersAndAmounts.length; i += 2) {
            shares.addObject().put("memberId", membersAndAmounts[i].toString())
                    .put("amount", new BigDecimal(membersAndAmounts[i + 1].toString()));
        }
        return payload.toString();
    }

    private static MockHttpServletRequestBuilder createExpense(TestIdentity actor, UUID household, String payload) {
        return post("/api/v1/households/{id}/expenses", household).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload);
    }

    private static MockHttpServletRequestBuilder updateExpense(TestIdentity actor, UUID expense, String payload) {
        return put("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload);
    }

    private static MockHttpServletRequestBuilder deleteExpense(TestIdentity actor, UUID expense) {
        return delete("/api/v1/expenses/{id}", expense).header(HttpHeaders.AUTHORIZATION, actor.bearer());
    }

    private static MockHttpServletRequestBuilder recordSettlement(TestIdentity actor, UUID household, UUID receiver,
                                                                  String amount, LocalDate date) {
        var payload = context.getBean(JsonMapper.class).createObjectNode().put("receiverId", receiver.toString())
                .put("amount", new BigDecimal(amount)).put("settlementDate", date.toString())
                .put("description", "Cash repayment");
        return post("/api/v1/households/{id}/settlements", household).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(payload.toString());
    }

    private static void assertBalances(TestIdentity actor, UUID household, java.util.Map<UUID, String> expected) throws Exception {
        var response = mvc.perform(get("/api/v1/households/{id}/balances", household)
                        .header(HttpHeaders.AUTHORIZATION, actor.bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currency").value("MAD"))
                .andExpect(jsonPath("$.balances.length()").value(expected.size())).andReturn().getResponse();
        var balances = context.getBean(JsonMapper.class).readTree(response.getContentAsByteArray()).get("balances");
        BigDecimal sum = BigDecimal.ZERO;
        for (var balance : balances) {
            UUID userId = UUID.fromString(balance.get("userId").asString());
            BigDecimal net = balance.get("netBalance").decimalValue();
            assertEquals(0, new BigDecimal(expected.get(userId)).compareTo(net), "Unexpected balance for " + userId);
            sum = sum.add(net);
        }
        assertEquals(0, sum.signum());
    }

    private static void inTransaction(Consumer<EntityManager> test) {
        EntityManagerFactory factory = context.getBean(EntityManagerFactory.class);
        try (EntityManager entityManager = factory.createEntityManager()) {
            var transaction = entityManager.getTransaction();
            transaction.begin();
            try {
                test.accept(entityManager);
            } finally {
                if (transaction.isActive()) {
                    transaction.rollback();
                }
            }
        }
    }

    @RestController
    static class TestController {

        @GetMapping({"/api/v1/test-resource", "/api/v1/admin/test-resource", "/api/v1/moderation/test-resource"})
        String read() {
            return "ok";
        }

        @PostMapping("/api/v1/test-resource")
        TestInput create(@Valid @RequestBody TestInput input) {
            return input;
        }
    }

    record TestInput(@NotBlank String name) {
    }
}
