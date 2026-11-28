package ma.s7hab.backend.user.profile;

import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    Optional<UserProfile> findByUser_Id(UUID userId);

    @EntityGraph(attributePaths = "user")
    Optional<UserProfile> findByUser_IdAndUser_Status(UUID userId, User.Status status);
}
