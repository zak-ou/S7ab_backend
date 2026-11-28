package ma.s7hab.backend.common.response;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

public record ApiError(int status, String error, String message, String path, List<Violation> violations) {

    public static ApiError of(HttpStatusCode status, String message, String path) {
        return of(status, message, path, List.of());
    }

    public static ApiError of(HttpStatusCode status, String message, String path, List<Violation> violations) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        String reason = knownStatus != null ? knownStatus.getReasonPhrase() : "HTTP Error";
        return new ApiError(status.value(), reason, message, path, List.copyOf(violations));
    }

    public record Violation(String field, String message) {
    }
}
