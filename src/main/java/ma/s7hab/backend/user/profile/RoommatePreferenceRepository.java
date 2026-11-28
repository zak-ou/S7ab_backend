package ma.s7hab.backend.user.profile;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface RoommatePreferenceRepository extends JpaRepository<RoommatePreference, UUID> {

    Optional<RoommatePreference> findByProfile_Id(UUID profileId);
}
