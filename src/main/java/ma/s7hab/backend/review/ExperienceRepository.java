package ma.s7hab.backend.review;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ExperienceRepository extends JpaRepository<RoommateExperience, UUID> {

    @Query("""
            select e from RoommateExperience e where e.first.id = :actor or e.second.id = :actor
            """)
    Page<RoommateExperience> inbox(UUID actor, Pageable page);

    @Query("""
            select e from RoommateExperience e where e.id = :id and (e.first.id = :actor or e.second.id = :actor)
            """)
    Optional<RoommateExperience> findForParticipant(UUID id, UUID actor);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select e from RoommateExperience e where e.id = :id and (e.first.id = :actor or e.second.id = :actor)
            """)
    Optional<RoommateExperience> lockForParticipant(UUID id, UUID actor);

    boolean existsByFirst_IdAndSecond_IdAndStartDateAndEndDate(UUID first, UUID second, LocalDate start, LocalDate end);

    @Query("""
            select count(e) from RoommateExperience e
              where e.first.id = :first and e.second.id = :second and e.status <> :cancelled
                and e.startDate <= :end and e.endDate >= :start
            """)
    long overlapping(UUID first, UUID second, LocalDate start, LocalDate end, RoommateExperience.Status cancelled);
}
