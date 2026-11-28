package ma.s7hab.backend.common;

import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final String serviceName;

    public HealthController(@Value("${spring.application.name}") String serviceName) {
        this.serviceName = serviceName;
    }

    @GetMapping(ApiPaths.HEALTH)
    public HealthResponse health() {
        return new HealthResponse("UP", serviceName);
    }

    public record HealthResponse(String status, String service) {
    }
}
