package ma.s7hab.backend.expense;

import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HouseholdController {

    private final HouseholdService households;

    HouseholdController(HouseholdService households) {
        this.households = households;
    }

    @PostMapping(ApiPaths.HOUSEHOLDS)
    ResponseEntity<HouseholdDtos.HouseholdView> create(@AuthenticationPrincipal Jwt principal,
                                                       @Valid @RequestBody HouseholdDtos.CreateHousehold request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(households.create(principal, request));
    }

    @GetMapping(ApiPaths.HOUSEHOLDS)
    ResponseEntity<HouseholdDtos.PageView<HouseholdDtos.HouseholdView>> mine(@AuthenticationPrincipal Jwt principal,
                                                                          @Valid @ModelAttribute HouseholdDtos.PageQuery query) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(households.mine(principal, query));
    }

    @GetMapping(ApiPaths.HOUSEHOLD_MEMBERS)
    ResponseEntity<HouseholdDtos.PageView<HouseholdDtos.MemberView>> members(@AuthenticationPrincipal Jwt principal,
                                                                           @PathVariable UUID id,
                                                                           @Valid @ModelAttribute HouseholdDtos.PageQuery query) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(households.members(principal, id, query));
    }

    @PostMapping(ApiPaths.HOUSEHOLD_MEMBERS)
    ResponseEntity<HouseholdDtos.MemberView> add(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                 @Valid @RequestBody HouseholdDtos.AddMember request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(households.add(principal, id, request));
    }

    @DeleteMapping(ApiPaths.HOUSEHOLD_MEMBERS + "/{memberId}")
    ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                @PathVariable UUID memberId) {
        households.remove(principal, id, memberId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @DeleteMapping(ApiPaths.HOUSEHOLD_MEMBERS + "/me")
    ResponseEntity<Void> leave(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        households.leave(principal, id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
