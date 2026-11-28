package ma.s7hab.backend.auth;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class LoginRateLimiter {

    private static final int MAX_REQUESTS_PER_IP = 30;
    private static final int MAX_REQUESTS_PER_ACCOUNT = 5;

    private final Cache<String, AtomicInteger> addresses = newWindow();
    private final Cache<String, AtomicInteger> accounts = newWindow();

    void checkAttempt(String address, String email) {
        if (exceedsLimit(addresses, address, MAX_REQUESTS_PER_IP)
                || exceedsLimit(accounts, email, MAX_REQUESTS_PER_ACCOUNT)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts. Try again later.");
        }
    }

    private static Cache<String, AtomicInteger> newWindow() {
        return Caffeine.newBuilder().maximumSize(50_000).expireAfterWrite(Duration.ofMinutes(15)).build();
    }

    private static boolean exceedsLimit(Cache<String, AtomicInteger> cache, String key, int limit) {
        return cache.get(key, ignored -> new AtomicInteger()).updateAndGet(n -> Math.min(n + 1, limit + 1)) > limit;
    }
}
