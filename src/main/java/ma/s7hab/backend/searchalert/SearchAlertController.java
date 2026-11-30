package ma.s7hab.backend.searchalert;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.SEARCH_ALERTS)
class SearchAlertController {
    private final SearchAlertService service;

    SearchAlertController(SearchAlertService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<SearchAlertDtos.Item> create(@AuthenticationPrincipal Jwt principal, @Valid @RequestBody SearchAlertDtos.Write input) {
        var alert = service.create(principal, input);
        return ResponseEntity.created(URI.create(ApiPaths.SEARCH_ALERTS + "/" + alert.id()))
                .cacheControl(CacheControl.noStore()).body(alert);
    }

    @GetMapping
    ResponseEntity<SearchAlertDtos.PageView> list(@AuthenticationPrincipal Jwt principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return noStore(service.list(principal, page, size));
    }

    @GetMapping("/{id}")
    ResponseEntity<SearchAlertDtos.Item> get(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return noStore(service.get(principal, id));
    }

    @PutMapping("/{id}")
    ResponseEntity<SearchAlertDtos.Item> update(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
            @Valid @RequestBody SearchAlertDtos.Write input) {
        return noStore(service.update(principal, id, input));
    }

    @PatchMapping("/{id}/status")
    ResponseEntity<SearchAlertDtos.Item> status(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
            @Valid @RequestBody SearchAlertDtos.Status input) {
        return noStore(service.status(principal, id, input.active()));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        service.delete(principal, id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
