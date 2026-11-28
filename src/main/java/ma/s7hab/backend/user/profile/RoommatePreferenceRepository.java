package ma.s7hab.backend.user.profile;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RoommatePreferenceRepository extends JpaRepository<RoommatePreference, UUID> {

    Optional<RoommatePreference> findByProfile_Id(UUID profileId);

    @Query("""
            select new ma.s7hab.backend.user.profile.MatchingPreferences(
                p.budgetMin, p.budgetMax, p.preferredCity, p.preferredNeighborhood, p.desiredMoveInDate, p.lifestylePreference)
            from RoommatePreference p where p.profile.user.id = :userId
            """)
    Optional<MatchingPreferences> findMatchingPreferencesByUserId(UUID userId);
}
