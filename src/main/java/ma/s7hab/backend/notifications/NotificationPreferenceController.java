package ma.s7hab.backend.notifications;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.NOTIFICATION_PREFERENCES)
class NotificationPreferenceController {
    private final NotificationPreferenceService service;

    NotificationPreferenceController(NotificationPreferenceService service) {
        this.service = service;
    }

    @GetMapping
    ResponseEntity<NotificationPreferenceValues> get(@AuthenticationPrincipal Jwt principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(principal));
    }

    @PutMapping
    ResponseEntity<NotificationPreferenceValues> update(@AuthenticationPrincipal Jwt principal,
            @RequestBody @Valid NotificationPreferenceValues values) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.update(principal, values));
    }
}
