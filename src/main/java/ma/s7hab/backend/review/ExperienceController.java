package ma.s7hab.backend.review;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ExperienceController {

    private final ExperienceService experiences;

    ExperienceController(ExperienceService experiences) {
        this.experiences = experiences;
    }

    @PostMapping(ApiPaths.EXPERIENCES)
    ResponseEntity<ReviewDtos.ExperienceView> propose(@AuthenticationPrincipal Jwt principal,
                                                      @Valid @RequestBody ReviewDtos.ExperienceRequest request) {
        var view = experiences.propose(principal, request);
        return ResponseEntity.created(URI.create(ApiPaths.EXPERIENCES + "/" + view.id()))
                .cacheControl(CacheControl.noStore()).body(view);
    }

    @GetMapping(ApiPaths.EXPERIENCES)
    ResponseEntity<ReviewDtos.PageView<ReviewDtos.ExperienceView>> mine(@AuthenticationPrincipal Jwt principal,
                                                                       @Valid @ModelAttribute ReviewDtos.PageQuery query) {
        return privateResponse(experiences.mine(principal, query));
    }

    @GetMapping(ApiPaths.EXPERIENCE)
    ResponseEntity<ReviewDtos.ExperienceView> find(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return privateResponse(experiences.find(principal, id));
    }

    @PatchMapping(ApiPaths.EXPERIENCE + "/confirm")
    ResponseEntity<ReviewDtos.ExperienceView> confirm(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return privateResponse(experiences.confirm(principal, id));
    }

    @PatchMapping(ApiPaths.EXPERIENCE + "/complete")
    ResponseEntity<ReviewDtos.ExperienceView> complete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return privateResponse(experiences.complete(principal, id));
    }

    @PatchMapping(ApiPaths.EXPERIENCE + "/cancel")
    ResponseEntity<ReviewDtos.ExperienceView> cancel(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return privateResponse(experiences.cancel(principal, id));
    }

    private static <T> ResponseEntity<T> privateResponse(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
