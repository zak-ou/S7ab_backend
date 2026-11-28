package ma.s7hab.testing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import ma.s7hab.backend.S7habBackendApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertNull;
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
                        "spring.datasource.url=jdbc:h2:mem:s7hab",
                        "spring.datasource.username=sa",
                        "spring.datasource.password=",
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
