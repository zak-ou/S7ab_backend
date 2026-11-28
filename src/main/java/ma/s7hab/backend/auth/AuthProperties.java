package ma.s7hab.backend.auth;

import java.time.Duration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.auth")
public record AuthProperties(
        @NotBlank String issuer,
        @NotBlank String audience,
        @NotNull Duration accessTtl,
        @NotNull Duration refreshTtl) {

    @AssertTrue(message = "Access TTL must be between one second and 30 minutes and shorter than refresh TTL")
    public boolean isTokenLifetimeValid() {
        return accessTtl != null && refreshTtl != null
                && accessTtl.compareTo(Duration.ofSeconds(1)) >= 0
                && accessTtl.compareTo(Duration.ofMinutes(30)) <= 0
                && refreshTtl.compareTo(accessTtl) > 0;
    }
}
