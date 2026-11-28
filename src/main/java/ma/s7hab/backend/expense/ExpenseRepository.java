package ma.s7hab.backend.expense;

import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.expense.HouseholdMember.MembershipStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    Page<Expense> findByHousehold_Id(UUID householdId, Pageable pageable);

    Optional<Expense> findByIdAndHousehold_Id(UUID id, UUID householdId);

    @Query("""
            select e.household.id from Expense e where e.id = :id and exists (
                select m.id from HouseholdMember m
                where m.household.id = e.household.id and m.user.id = :userId and m.status = :status
            )
            """)
    Optional<UUID> findHouseholdIdForMember(UUID id, UUID userId, MembershipStatus status);
}
