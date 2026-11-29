package ma.s7hab.backend.common.config;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.s7hab.backend.common.response.ApiError;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    private static final String[] PUBLIC_ROUTES = {
        ApiPaths.HEALTH,
        "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness",
        "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, UrlBasedCorsConfigurationSource corsSource,
                                           JsonMapper jsonMapper) throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        var cookieRequests = new OrRequestMatcher(
                paths.matcher(HttpMethod.POST, ApiPaths.AUTH + "/login"),
                paths.matcher(HttpMethod.POST, ApiPaths.AUTH + "/refresh"),
                paths.matcher(HttpMethod.POST, ApiPaths.AUTH + "/logout"));
        var csrfTokens = new CookieCsrfTokenRepository();
        csrfTokens.setCookieName("__Host-s7hab-csrf");
        csrfTokens.setCookiePath("/");
        csrfTokens.setHeaderName("X-CSRF-TOKEN");
        csrfTokens.setCookieCustomizer(cookie -> cookie.secure(true).httpOnly(true).sameSite("Strict"));

        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        var jwtAuthentication = new JwtAuthenticationConverter();
        jwtAuthentication.setJwtGrantedAuthoritiesConverter(authorities);

        AuthenticationEntryPoint entryPoint = (request, response, exception) -> {
            String challenge = exception instanceof InvalidBearerTokenException ? "Bearer error=\"invalid_token\"" : "Bearer";
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, challenge);
            writeError(request, response, jsonMapper, HttpStatus.UNAUTHORIZED, "A valid access token is required.");
        };

        return http
                .cors(cors -> cors.configurationSource(corsSource))
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens).requireCsrfProtectionMatcher(cookieRequests))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(resource -> resource
                        .authenticationEntryPoint(entryPoint)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                            if (token.hasClaim("s7hab_purpose")) {
                                throw new InvalidBearerTokenException("A dedicated token cannot authenticate REST requests.");
                            }
                            return jwtAuthentication.convert(token);
                        })))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler((request, response, exception) -> writeError(
                                request, response, jsonMapper, HttpStatus.FORBIDDEN, "Access is denied.")))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_ROUTES).permitAll()
                        .requestMatchers(HttpMethod.GET, "/ws/notifications").permitAll()
                        .requestMatchers(HttpMethod.HEAD, PUBLIC_ROUTES).permitAll()
                        .requestMatchers(HttpMethod.GET, ApiPaths.AUTH + "/csrf", ApiPaths.PUBLIC_PROFILE, ApiPaths.PUBLIC_VERIFICATION_STATUS, ApiPaths.USER_REVIEWS).permitAll()
                        .requestMatchers(HttpMethod.HEAD, ApiPaths.PUBLIC_PROFILE, ApiPaths.PUBLIC_VERIFICATION_STATUS, ApiPaths.USER_REVIEWS).permitAll()
                        .requestMatchers(HttpMethod.GET, ApiPaths.LISTINGS, ApiPaths.LISTING_SEARCH, ApiPaths.LISTING, ApiPaths.LISTING_IMAGE)
                        .permitAll()
                        .requestMatchers(HttpMethod.HEAD, ApiPaths.LISTINGS, ApiPaths.LISTING_SEARCH, ApiPaths.LISTING, ApiPaths.LISTING_IMAGE)
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, ApiPaths.AUTH + "/register", ApiPaths.AUTH + "/login",
                                ApiPaths.AUTH + "/refresh", ApiPaths.AUTH + "/logout").permitAll()
                        .requestMatchers(ApiPaths.V1 + "/admin/**").hasRole("ADMIN")
                        .requestMatchers(ApiPaths.V1 + "/moderation/**").hasAnyRole("ADMIN", "MODERATOR")
                        .anyRequest().authenticated())
                .build();
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") String configuredOrigins) {
        List<String> origins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (origins.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalArgumentException("CORS_ALLOWED_ORIGINS must contain explicit frontend origins.");
        }

        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Accept", "Authorization", "Content-Type", "X-CSRF-TOKEN"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(ApiPaths.V1 + "/**", cors);
        return source;
    }

    private static void writeError(HttpServletRequest request, HttpServletResponse response, JsonMapper jsonMapper,
                                   HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), ApiError.of(status, message, request.getRequestURI()));
    }
}
