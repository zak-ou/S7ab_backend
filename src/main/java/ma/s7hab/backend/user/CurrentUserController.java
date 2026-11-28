package ma.s7hab.backend.user;

import java.util.List;
import java.util.UUID;

import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class CurrentUserController {

    private final UserRepository users;

    CurrentUserController(UserRepository users) {
        this.users = users;
    }

    @GetMapping(ApiPaths.V1 + "/users/me")
    ResponseEntity<Profile> currentUser(@AuthenticationPrincipal Jwt token) {
        if (token == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        User user = users.findWithRolesById(UUID.fromString(token.getSubject()))
                .filter(candidate -> candidate.getStatus() == User.Status.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required."));
        var profile = new Profile(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
                user.getPhoneNumber(), user.getGender(), user.getStatus(),
                user.getRoles().stream().map(Role::getName).sorted().toList());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profile);
    }

    record Profile(UUID id, String firstName, String lastName, String email, String phoneNumber,
                   User.Gender gender, User.Status status, List<String> roles) {
    }
}
