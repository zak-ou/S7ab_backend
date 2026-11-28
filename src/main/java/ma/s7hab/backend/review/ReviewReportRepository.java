package ma.s7hab.backend.review;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ReviewReportRepository extends JpaRepository<ReviewReport, UUID> {

    boolean existsByReview_IdAndReporter_Id(UUID reviewId, UUID reporterId);

    boolean existsByReview_IdAndStatus(UUID reviewId, ReviewReport.Status status);

    Page<ReviewReport> findByStatus(ReviewReport.Status status, Pageable page);

    @Modifying
    @Query("""
            update ReviewReport r set r.status = :resolved, r.resolution = :action
            where r.review.id = :reviewId and r.status = :open
            """)
    int resolveOpen(UUID reviewId, ReviewReport.Status open, ReviewReport.Status resolved, ReviewModerationAction action);
}
