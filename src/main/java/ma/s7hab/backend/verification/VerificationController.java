package ma.s7hab.backend.verification;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class VerificationController {

    private final VerificationService verification;

    VerificationController(VerificationService verification) {
        this.verification = verification;
    }

    @PostMapping(value = ApiPaths.VERIFICATIONS + "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<VerificationDtos.OwnerView> submit(@AuthenticationPrincipal Jwt principal,
                                                       @RequestParam String documentType,
                                                       @RequestPart("file") MultipartFile file) {
        var result = verification.submit(principal, documentType, file);
        return ResponseEntity.created(URI.create(ApiPaths.MY_VERIFICATIONS + "/" + result.id()))
                .cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping(ApiPaths.PUBLIC_VERIFICATION_STATUS)
    ResponseEntity<VerificationDtos.PublicStatus> publicStatus(@PathVariable UUID id) {
        return noStore(new VerificationDtos.PublicStatus(verification.isVerified(id)));
    }

    @GetMapping(ApiPaths.MY_VERIFICATIONS)
    ResponseEntity<VerificationDtos.PageView<VerificationDtos.OwnerView>> mine(
            @AuthenticationPrincipal Jwt principal, @Valid @ModelAttribute VerificationDtos.PageQuery query) {
        return noStore(verification.mine(principal, query));
    }

    @GetMapping(ApiPaths.MY_VERIFICATIONS + "/{id}")
    ResponseEntity<VerificationDtos.OwnerView> mine(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return noStore(verification.mine(principal, id));
    }

    @GetMapping(ApiPaths.ADMIN_VERIFICATIONS)
    ResponseEntity<VerificationDtos.PageView<VerificationDtos.AdminView>> inbox(
            @AuthenticationPrincipal Jwt principal, @Valid @ModelAttribute VerificationDtos.AdminQuery query) {
        return noStore(verification.inbox(principal, query));
    }

    @GetMapping(ApiPaths.ADMIN_VERIFICATIONS + "/{id}/document")
    ResponseEntity<Resource> download(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        var result = verification.download(principal, id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(result.mediaType())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(result.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(result.content());
    }

    @PatchMapping(ApiPaths.ADMIN_VERIFICATIONS + "/{id}/approve")
    ResponseEntity<VerificationDtos.AdminView> approve(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return noStore(verification.approve(principal, id));
    }

    @PatchMapping(ApiPaths.ADMIN_VERIFICATIONS + "/{id}/reject")
    ResponseEntity<VerificationDtos.AdminView> reject(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                      @Valid @RequestBody VerificationDtos.RejectRequest request) {
        return noStore(verification.reject(principal, id, request.reason()));
    }

    private static <T> ResponseEntity<T> noStore(T view) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view);
    }
}
