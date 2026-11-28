package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "expense_shares")
class ExpenseShare {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // The composite database foreign keys require both references to belong to this household.
    @Column(name = "household_id", nullable = false, updatable = false)
    private UUID householdId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "expense_id", nullable = false, updatable = false)
    private Expense expense;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, updatable = false)
    private HouseholdMember member;

    @Column(name = "share_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal shareAmount;

    @Column(name = "settled_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal settledAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected ExpenseShare() {
    }

    ExpenseShare(Expense expense, HouseholdMember member, BigDecimal amount, LocalDateTime now) {
        this.householdId = expense.household().id();
        this.expense = expense;
        this.member = member;
        this.shareAmount = amount;
        this.settledAmount = expense.payerId().equals(member.user().getId()) ? amount : BigDecimal.ZERO.setScale(2);
        this.createdAt = now;
        this.updatedAt = now;
    }

    BigDecimal outstanding() {
        return shareAmount.subtract(settledAmount);
    }

    BigDecimal applySettlement(BigDecimal remaining, LocalDateTime now) {
        BigDecimal applied = remaining.min(outstanding());
        settledAmount = settledAmount.add(applied);
        updatedAt = now;
        return remaining.subtract(applied);
    }

    UUID id() { return id; }
    HouseholdMember member() { return member; }
    BigDecimal shareAmount() { return shareAmount; }
    BigDecimal settledAmount() { return settledAmount; }
    LocalDateTime createdAt() { return createdAt; }
    LocalDateTime updatedAt() { return updatedAt; }
}
