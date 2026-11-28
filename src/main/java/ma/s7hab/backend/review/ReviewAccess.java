package ma.s7hab.backend.review;

import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class ReviewAccess {

    private final UserRepository users;

    ReviewAccess(UserRepository users) {
        this.users = users;
    }

    UUID activeUser(Jwt principal) {
        UUID id = subject(principal);
        if (!users.existsByIdAndStatus(id, User.Status.ACTIVE)) {
            throw unauthorized();
        }
        return id;
    }

    User administrator(Jwt principal) {
        User user = users.findWithRolesById(subject(principal))
                .filter(account -> account.getStatus() == User.Status.ACTIVE)
                .orElseThrow(ReviewAccess::unauthorized);
        if (user.getRoles().stream().noneMatch(role -> "ADMIN".equals(role.getName()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required.");
        }
        return user;
    }

    private static UUID subject(Jwt principal) {
        if (principal == null) {
            throw unauthorized();
        }
        return UUID.fromString(principal.getSubject());
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }
}
