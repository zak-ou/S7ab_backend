package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface SettlementRepository extends JpaRepository<Settlement, UUID> {

    Page<Settlement> findByHousehold_Id(UUID householdId, Pageable pageable);

    @Query(value = """
            SELECT CAST(m.user_id AS VARCHAR(36)) AS "userId", m.status AS "status",
                COALESCE(SUM(l.expenses_paid), 0) AS "expensesPaid",
                COALESCE(SUM(l.shares_owed), 0) AS "sharesOwed",
                COALESCE(SUM(l.repayments_paid), 0) AS "repaymentsPaid",
                COALESCE(SUM(l.repayments_received), 0) AS "repaymentsReceived"
            FROM household_members m
            LEFT JOIN (
                SELECT paid_by AS user_id, SUM(amount) AS expenses_paid, 0 AS shares_owed,
                    0 AS repayments_paid, 0 AS repayments_received
                FROM expenses WHERE household_id = :householdId GROUP BY paid_by
                UNION ALL
                SELECT hm.user_id, 0, SUM(s.share_amount), 0, 0
                FROM expense_shares s JOIN household_members hm ON hm.id = s.member_id
                WHERE s.household_id = :householdId GROUP BY hm.user_id
                UNION ALL
                SELECT payer_id, 0, 0, SUM(amount), 0
                FROM settlements WHERE household_id = :householdId GROUP BY payer_id
                UNION ALL
                SELECT receiver_id, 0, 0, 0, SUM(amount)
                FROM settlements WHERE household_id = :householdId GROUP BY receiver_id
            ) l ON m.user_id = l.user_id
            WHERE m.household_id = :householdId
            GROUP BY m.user_id, m.status
            ORDER BY m.user_id
            """, nativeQuery = true)
    List<BalanceTotals> balanceTotals(UUID householdId);

    interface BalanceTotals {
        String getUserId();
        String getStatus();
        BigDecimal getExpensesPaid();
        BigDecimal getSharesOwed();
        BigDecimal getRepaymentsPaid();
        BigDecimal getRepaymentsReceived();
    }
}
