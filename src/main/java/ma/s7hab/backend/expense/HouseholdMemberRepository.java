package ma.s7hab.backend.expense;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.expense.HouseholdMember.HouseholdRole;
import ma.s7hab.backend.expense.HouseholdMember.MembershipStatus;
import ma.s7hab.backend.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface HouseholdMemberRepository extends JpaRepository<HouseholdMember, UUID> {

    @EntityGraph(attributePaths = "household")
    Page<HouseholdMember> findByUser_IdAndStatus(UUID userId, MembershipStatus status, Pageable pageable);

    Page<HouseholdMember> findByHousehold_Id(UUID householdId, Pageable pageable);

    Optional<HouseholdMember> findByHousehold_IdAndUser_IdAndStatus(UUID householdId, UUID userId, MembershipStatus status);

    Optional<HouseholdMember> findByIdAndHousehold_IdAndStatus(UUID id, UUID householdId, MembershipStatus status);

    boolean existsByHousehold_IdAndUser_IdAndStatus(UUID householdId, UUID userId, MembershipStatus status);

    boolean existsByHousehold_IdAndUser_Id(UUID householdId, UUID userId);

    long countByHousehold_IdAndRoleAndStatusAndUser_Status(
            UUID householdId, HouseholdRole role, MembershipStatus membership, User.Status account);

    List<HouseholdMember> findByHousehold_IdAndIdInAndStatusAndUser_Status(
            UUID householdId, Collection<UUID> ids, MembershipStatus membership, User.Status account);
}
