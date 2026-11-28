package ma.s7hab.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class S7habBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(S7habBackendApplication.class, args);
    }
}
