package ma.s7hab.backend.review;

import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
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
class ReviewController {

    private final ReviewService reviews;

    ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping(ApiPaths.USER_REVIEWS)
    ResponseEntity<ReviewDtos.ReviewView> create(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                 @Valid @RequestBody ReviewDtos.CreateReview request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(reviews.create(principal, id, request));
    }

    @GetMapping(ApiPaths.USER_REVIEWS)
    ResponseEntity<ReviewDtos.PublicReviews> published(@PathVariable UUID id,
                                                      @Valid @ModelAttribute ReviewDtos.PageQuery query) {
        return noStore(reviews.published(id, query));
    }

    @GetMapping(ApiPaths.MY_REVIEWS)
    ResponseEntity<ReviewDtos.PageView<ReviewDtos.ReviewView>> mine(@AuthenticationPrincipal Jwt principal,
                                                                  @Valid @ModelAttribute ReviewDtos.PageQuery query) {
        return noStore(reviews.mine(principal, query));
    }

    @PatchMapping(ApiPaths.REVIEW)
    ResponseEntity<ReviewDtos.ReviewView> edit(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                               @Valid @RequestBody ReviewDtos.EditReview request) {
        return noStore(reviews.edit(principal, id, request));
    }

    @PostMapping(ApiPaths.REVIEW + "/report")
    ResponseEntity<ReviewDtos.ReportReceipt> report(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                     @Valid @RequestBody ReviewDtos.ReportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(reviews.report(principal, id, request));
    }

    @GetMapping(ApiPaths.ADMIN_REVIEWS)
    ResponseEntity<ReviewDtos.PageView<ReviewDtos.ReviewView>> queue(@AuthenticationPrincipal Jwt principal,
                                                                    @Valid @ModelAttribute ReviewDtos.AdminReviewQuery query) {
        return noStore(reviews.adminQueue(principal, query));
    }

    @GetMapping(ApiPaths.ADMIN_REVIEWS + "/reports")
    ResponseEntity<ReviewDtos.PageView<ReviewDtos.ReportView>> reports(@AuthenticationPrincipal Jwt principal,
                                                                      @Valid @ModelAttribute ReviewDtos.AdminReportQuery query) {
        return noStore(reviews.adminReports(principal, query));
    }

    @PatchMapping(ApiPaths.ADMIN_REVIEWS + "/{id}/moderate")
    ResponseEntity<ReviewDtos.ModerationView> moderate(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                       @Valid @RequestBody ReviewDtos.ModerateRequest request) {
        return noStore(reviews.moderate(principal, id, request));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
