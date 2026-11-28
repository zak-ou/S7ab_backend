package ma.s7hab.backend.matching;

import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MatchingController {

    private final MatchingService matching;

    MatchingController(MatchingService matching) {
        this.matching = matching;
    }

    @GetMapping(ApiPaths.MY_RECOMMENDATIONS)
    ResponseEntity<MatchingDtos.RecommendationPage> recommendations(@AuthenticationPrincipal Jwt principal,
                                                                    @Valid @ModelAttribute MatchingDtos.PageQuery query) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(matching.recommendations(principal, query));
    }

    @GetMapping(ApiPaths.LISTING_COMPATIBILITY)
    ResponseEntity<MatchingDtos.Result> compatibility(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(matching.compatibility(principal, id));
    }
}
