package ma.s7hab.backend.review;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class ReviewService {

    private final ApplicationEventPublisher events;
    private final ReviewAccess access;
    private final UserRepository users;
    private final ExperienceRepository experiences;
    private final ReviewRepository reviews;
    private final ReviewReportRepository reports;
    private final ReviewModerationRepository moderation;
    private final Clock clock;

    ReviewService(ReviewAccess access, UserRepository users, ExperienceRepository experiences, ReviewRepository reviews,
                  ReviewReportRepository reports, ReviewModerationRepository moderation, Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        this.access = access;
        this.users = users;
        this.experiences = experiences;
        this.reviews = reviews;
        this.reports = reports;
        this.moderation = moderation;
        this.clock = clock;
    }

    @Transactional
    public ReviewDtos.ReviewView create(Jwt principal, UUID target, ReviewDtos.CreateReview request) {
        UUID author = access.activeUser(principal);
        if (author.equals(target)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot review yourself.");
        }
        RoommateExperience experience = experiences.lockForParticipant(request.experienceId(), author)
                .orElseThrow(ExperienceService::notFound);
        if (!experience.permitsReview(author, target)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A review requires a completed experience with this participant.");
        }
        if (!users.existsByIdAndStatus(target, User.Status.ACTIVE)) {
            throw userNotFound();
        }
        if (reviews.existsByExperience_IdAndReviewer_Id(experience.id(), author)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already reviewed this experience.");
        }
        return ReviewMapper.review(reviews.save(new Review(experience, users.getReferenceById(author),
                users.getReferenceById(target), request.rating().intValueExact(), normalized(request.comment()), now())));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReviewDtos.PublicReviews published(UUID userId, ReviewDtos.PageQuery query) {
        if (!users.existsByIdAndStatus(userId, User.Status.ACTIVE)) {
            throw userNotFound();
        }
        var page = reviews.findByReviewedUser_IdAndStatus(userId, Review.Status.PUBLISHED, query.pageable())
                .map(ReviewMapper::publicReview);
        var counts = reviews.ratingCounts(userId, Review.Status.PUBLISHED);
        return new ReviewDtos.PublicReviews(ReviewDtos.PageView.from(page), ReviewMapper.summary(counts));
    }

    public ReviewDtos.PageView<ReviewDtos.ReviewView> mine(Jwt principal, ReviewDtos.PageQuery query) {
        return ReviewDtos.PageView.from(reviews.findByReviewer_Id(access.activeUser(principal), query.pageable())
                .map(ReviewMapper::review));
    }

    @Transactional
    public ReviewDtos.ReviewView edit(Jwt principal, UUID id, ReviewDtos.EditReview request) {
        Review review = reviews.lockOwned(id, access.activeUser(principal)).orElseThrow(ReviewService::notFound);
        if (review.status() == Review.Status.HIDDEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A hidden review cannot be edited.");
        }
        if (request.rating() == null && !request.commentProvided()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a rating or a comment.");
        }
        int rating = request.rating() == null ? review.rating() : request.rating().intValueExact();
        String comment = request.commentProvided() ? normalized(request.comment()) : review.comment();
        if (rating != review.rating() || !Objects.equals(comment, review.comment())) {
            review.edit(rating, comment, now());
        }
        return ReviewMapper.review(review);
    }

    @Transactional
    public ReviewDtos.ReportReceipt report(Jwt principal, UUID id, ReviewDtos.ReportRequest request) {
        UUID reporter = access.activeUser(principal);
        Review review = reviews.lockById(id).filter(candidate -> candidate.status() == Review.Status.PUBLISHED)
                .orElseThrow(ReviewService::notFound);
        if (reporter.equals(review.reviewerId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot report your own review.");
        }
        if (reports.existsByReview_IdAndReporter_Id(id, reporter)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already reported this review.");
        }
        return ReviewMapper.receipt(reports.save(new ReviewReport(review, users.getReferenceById(reporter),
                ReviewReport.Reason.valueOf(request.reason()), normalized(request.details()), now())));
    }

    public ReviewDtos.PageView<ReviewDtos.ReviewView> adminQueue(Jwt principal, ReviewDtos.AdminReviewQuery query) {
        access.administrator(principal);
        var page = query.status() == null ? reviews.findAll(query.pageable())
                : reviews.findByStatus(Review.Status.valueOf(query.status()), query.pageable());
        return ReviewDtos.PageView.from(page.map(ReviewMapper::review));
    }

    public ReviewDtos.PageView<ReviewDtos.ReportView> adminReports(Jwt principal, ReviewDtos.AdminReportQuery query) {
        access.administrator(principal);
        var page = query.status() == null ? reports.findAll(query.pageable())
                : reports.findByStatus(ReviewReport.Status.valueOf(query.status()), query.pageable());
        return ReviewDtos.PageView.from(page.map(ReviewMapper::report));
    }

    @Transactional
    public ReviewDtos.ModerationView moderate(Jwt principal, UUID id, ReviewDtos.ModerateRequest request) {
        User admin = access.administrator(principal);
        Review review = reviews.lockById(id).orElseThrow(ReviewService::notFound);
        if (admin.getId().equals(review.reviewerId()) || admin.getId().equals(review.reviewedUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot moderate a review you are involved in.");
        }
        String reason = request.reason().strip();
        if (reason.length() < 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The decision reason must contain at least 10 characters.");
        }
        Review.Status decision = Review.Status.valueOf(request.status());
        if (decision == review.status() && !reports.existsByReview_IdAndStatus(id, ReviewReport.Status.OPEN)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The review already has this status.");
        }
        var time = now();
        var action = moderation.saveAndFlush(new ReviewModerationAction(review, admin, decision, reason, time));
        if (decision != review.status()) {
            review.moderate(decision, time);
            if (decision == Review.Status.PUBLISHED) {
                events.publishEvent(new ReviewApprovedEvent(review.reviewedUserId()));
            }
        }
        int resolved = reports.resolveOpen(id, ReviewReport.Status.OPEN, ReviewReport.Status.RESOLVED, action);
        return ReviewMapper.moderation(id, action, resolved);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String normalized(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ResponseStatusException userNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found.");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found.");
    }
}
