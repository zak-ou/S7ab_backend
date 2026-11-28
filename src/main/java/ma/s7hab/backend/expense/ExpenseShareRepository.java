package ma.s7hab.backend.expense;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface ExpenseShareRepository extends JpaRepository<ExpenseShare, UUID> {

    @Query("""
            select s from ExpenseShare s join fetch s.member m
            where s.expense.id = :expenseId order by m.id
            """)
    List<ExpenseShare> findDetails(UUID expenseId);

    @Modifying
    @Query("delete from ExpenseShare s where s.expense.id = :expenseId")
    void deleteForExpense(UUID expenseId);

    @Query("""
            select count(s) > 0 from ExpenseShare s join s.expense e join s.member m
            where e.id = :expenseId and m.user.id <> e.paidBy.id and s.settledAmount > 0
            """)
    boolean hasRepayment(UUID expenseId);

    @Query("""
            select count(s) > 0 from ExpenseShare s join s.expense e join s.member m
            where s.householdId = :householdId and s.shareAmount > s.settledAmount
              and (m.id = :memberId or e.paidBy.id = :userId)
            """)
    boolean hasOutstandingAmount(UUID householdId, UUID memberId, UUID userId);

    @Query("""
            select s from ExpenseShare s join s.expense e
            where s.householdId = :householdId and s.member.id = :payerMemberId and e.paidBy.id = :receiverId
              and e.expenseDate <= :settlementDate and s.shareAmount > s.settledAmount
            order by e.expenseDate, e.createdAt, e.id
            """)
    List<ExpenseShare> findOutstanding(UUID householdId, UUID payerMemberId, UUID receiverId, LocalDate settlementDate);
}
