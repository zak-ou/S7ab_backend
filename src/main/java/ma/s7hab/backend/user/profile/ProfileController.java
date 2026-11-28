package ma.s7hab.backend.user.profile;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProfileController {

    private final ProfileService profiles;

    ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping(ApiPaths.MY_PROFILE)
    ResponseEntity<ProfileDtos.PrivateProfile> ownProfile(@AuthenticationPrincipal Jwt principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.ownProfile(principal));
    }

    @PutMapping(ApiPaths.MY_PROFILE)
    ResponseEntity<ProfileDtos.PrivateProfile> putProfile(@AuthenticationPrincipal Jwt principal,
                                                          @Valid @RequestBody ProfileDtos.PutProfileRequest request) {
        return writeResponse(profiles.putProfile(principal, request), ApiPaths.MY_PROFILE);
    }

    @PatchMapping(ApiPaths.MY_PROFILE)
    ResponseEntity<ProfileDtos.PrivateProfile> patchProfile(@AuthenticationPrincipal Jwt principal,
                                                            @Valid @RequestBody ProfileDtos.PatchProfileRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.patchProfile(principal, request));
    }

    @GetMapping(ApiPaths.PUBLIC_PROFILE)
    ResponseEntity<ProfileDtos.PublicProfile> publicProfile(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.publicProfile(id));
    }

    @GetMapping(ApiPaths.MY_PREFERENCES)
    ResponseEntity<ProfileDtos.Preferences> ownPreferences(@AuthenticationPrincipal Jwt principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profiles.ownPreferences(principal));
    }

    @PutMapping(ApiPaths.MY_PREFERENCES)
    ResponseEntity<ProfileDtos.Preferences> putPreferences(@AuthenticationPrincipal Jwt principal,
                                                           @Valid @RequestBody ProfileDtos.PutPreferencesRequest request) {
        return writeResponse(profiles.putPreferences(principal, request), ApiPaths.MY_PREFERENCES);
    }

    private static <T> ResponseEntity<T> writeResponse(ProfileService.WriteResult<T> result, String location) {
        var response = result.created() ? ResponseEntity.created(URI.create(location)) : ResponseEntity.ok();
        return response.cacheControl(CacheControl.noStore()).body(result.body());
    }
}
