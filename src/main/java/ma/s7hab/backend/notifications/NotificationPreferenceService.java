package ma.s7hab.backend.notifications;

import java.util.UUID;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class NotificationPreferenceService {
    private final NotificationPreferenceRepository preferences;
    private final UserRepository users;

    NotificationPreferenceService(NotificationPreferenceRepository preferences, UserRepository users) {
        this.preferences = preferences;
        this.users = users;
    }

    @Transactional
    public NotificationPreferenceValues get(Jwt principal) {
        return loadOrCreate(principal).view();
    }

    @Transactional
    public NotificationPreferenceValues update(Jwt principal, NotificationPreferenceValues values) {
        var preference = loadOrCreate(principal);
        preference.update(values);
        return preference.view();
    }

    private NotificationPreference loadOrCreate(Jwt principal) {
        if (principal == null) throw unauthorized();
        UUID id = UUID.fromString(principal.getSubject());
        // Serializes initial creation and updates for the same member.
        var user = users.findByIdForUpdate(id).filter(value -> value.getStatus() == User.Status.ACTIVE)
                .orElseThrow(NotificationPreferenceService::unauthorized);
        return preferences.findById(id).orElseGet(() -> preferences.save(new NotificationPreference(user)));
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }
}
