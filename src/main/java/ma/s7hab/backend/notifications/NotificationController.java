package ma.s7hab.backend.notifications;

import java.util.UUID;

import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.NOTIFICATIONS)
class NotificationController {
    private final NotificationService service;

    NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    ResponseEntity<NotificationDtos.PageView> list(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return privateResponse(service.list(principal, page, size));
    }

    @GetMapping("/unread-count")
    ResponseEntity<NotificationDtos.UnreadCount> unread(@AuthenticationPrincipal Jwt principal) {
        return privateResponse(service.unread(principal));
    }

    @PatchMapping("/{id}/read")
    ResponseEntity<NotificationDtos.Item> read(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return privateResponse(service.read(principal, id));
    }

    @PatchMapping("/read-all")
    ResponseEntity<Void> readAll(@AuthenticationPrincipal Jwt principal) {
        service.readAll(principal);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        service.delete(principal, id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @DeleteMapping
    ResponseEntity<Void> deleteAll(@AuthenticationPrincipal Jwt principal) {
        service.deleteAll(principal);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private static <T> ResponseEntity<T> privateResponse(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value);
    }
}
