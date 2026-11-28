package ma.s7hab.backend.review;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ReviewRepository extends JpaRepository<Review, UUID> {

    boolean existsByExperience_IdAndReviewer_Id(UUID experienceId, UUID reviewerId);

    Page<Review> findByReviewer_Id(UUID reviewerId, Pageable page);

    Page<Review> findByReviewedUser_IdAndStatus(UUID reviewedUserId, Review.Status status, Pageable page);

    Page<Review> findByStatus(Review.Status status, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Review r where r.id = :id")
    Optional<Review> lockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Review r where r.id = :id and r.reviewer.id = :reviewer")
    Optional<Review> lockOwned(UUID id, UUID reviewer);

    @Query("""
            select r.rating as stars, count(r) as total from Review r
            where r.reviewedUser.id = :userId and r.status = :status
            group by r.rating
            """)
    List<RatingCount> ratingCounts(UUID userId, Review.Status status);

    interface RatingCount {
        int getStars();
        long getTotal();
    }
}
