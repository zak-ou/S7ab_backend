package ma.s7hab.backend.review;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

final class ReviewMapper {

    private ReviewMapper() {
    }

    static ReviewDtos.ExperienceView experience(RoommateExperience e) {
        return new ReviewDtos.ExperienceView(e.id(), e.firstUserId(), e.secondUserId(), e.listingId(),
                e.startDate(), e.endDate(), e.status(), e.firstConfirmedAt(), e.secondConfirmedAt(),
                e.firstCompletedAt(), e.secondCompletedAt(), e.createdAt(), e.updatedAt());
    }

    static ReviewDtos.PublicReview publicReview(Review r) {
        return new ReviewDtos.PublicReview(r.id(), r.rating(), r.comment(), r.createdAt(), r.updatedAt());
    }

    static ReviewDtos.ReviewView review(Review r) {
        return new ReviewDtos.ReviewView(r.id(), r.experienceId(), r.reviewerId(), r.reviewedUserId(), r.rating(),
                r.comment(), r.status(), r.createdAt(), r.updatedAt());
    }

    static ReviewDtos.ReportReceipt receipt(ReviewReport report) {
        return new ReviewDtos.ReportReceipt(report.id(), report.reviewId(), report.status(), report.createdAt());
    }

    static ReviewDtos.ReportView report(ReviewReport report) {
        return new ReviewDtos.ReportView(report.id(), report.reviewId(), report.reportingUserId(), report.reason(),
                report.details(), report.status(), report.resolutionId(), report.createdAt());
    }

    static ReviewDtos.ModerationView moderation(UUID reviewId, ReviewModerationAction action, int resolvedReports) {
        return new ReviewDtos.ModerationView(action.id(), reviewId, action.administratorId(), action.previousStatus(),
                action.decision(), action.reason(), action.createdAt(), resolvedReports);
    }

    static ReviewDtos.RatingSummary summary(List<ReviewRepository.RatingCount> counts) {
        var distribution = new LinkedHashMap<Integer, Long>();
        for (int stars = 1; stars <= 5; stars++) {
            distribution.put(stars, 0L);
        }
        long total = 0;
        BigDecimal points = BigDecimal.ZERO;
        for (ReviewRepository.RatingCount count : counts) {
            distribution.put(count.getStars(), count.getTotal());
            total += count.getTotal();
            points = points.add(BigDecimal.valueOf(count.getTotal()).multiply(BigDecimal.valueOf(count.getStars())));
        }
        var average = total == 0 ? null : points.divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
        return new ReviewDtos.RatingSummary(average, total, distribution);
    }
}
