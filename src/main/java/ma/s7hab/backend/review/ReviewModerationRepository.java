package ma.s7hab.backend.review;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ReviewModerationRepository extends JpaRepository<ReviewModerationAction, UUID> {
}
