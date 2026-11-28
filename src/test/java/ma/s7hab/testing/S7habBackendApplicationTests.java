package ma.s7hab.testing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import ma.s7hab.backend.S7habBackendApplication;
import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.listing.ListingImage;
import ma.s7hab.backend.user.Role;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.verification.VerificationDocument;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class S7habBackendApplicationTests {

    private static ConfigurableApplicationContext context;
    private static MockMvc mvc;

    @BeforeAll
    static void startApplication() {
        // Spring's JUnit extension requires JUnit 6. Start the full context through Boot for JUnit 5.
        context = new SpringApplicationBuilder(S7habBackendApplication.class, TestController.class)
                .initializers(application -> TestPropertyValues.of(
                        "server.port=0",
                        "spring.datasource.url=" + System.getenv().getOrDefault("S7HAB_TEST_DB_URL", "jdbc:h2:mem:s7hab"),
                        "spring.datasource.username=" + System.getenv().getOrDefault("S7HAB_TEST_DB_USER", "sa"),
                        "spring.datasource.password=" + System.getenv().getOrDefault("S7HAB_TEST_DB_PASSWORD", ""),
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
    void anonymousRequestsReceiveJsonWithoutAnAuthenticationChallengeOrSession() throws Exception {
        mvc.perform(get("/api/v1/test-resource"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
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
        assertTrue(appliedVersions.containsAll(Set.of("1", "2")));
    }

    @Test
    void allEntitiesAndRelationshipsRoundTrip() {
        inTransaction(entityManager -> {
            Role member = new Role("MEMBER");
            Role moderator = new Role("MODERATOR");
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
            VerificationDocument document = new VerificationDocument(user, "STUDENT_CARD", "private/card.webp");
            entityManager.persist(document);
            entityManager.flush();
            entityManager.clear();

            User savedUser = entityManager.find(User.class, user.getId());
            assertEquals("samira@example.test", savedUser.getEmail());
            assertEquals(Set.of("MEMBER", "MODERATOR"),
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

        @GetMapping("/api/v1/test-resource")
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
