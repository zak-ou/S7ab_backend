package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ma.s7hab.backend.user.User;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "expenses")
class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false, updatable = false)
    private SharedHousehold household;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paid_by", nullable = false, updatable = false)
    private User paidBy;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 24)
    private ExpenseCategory category;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Expense() {
    }

    Expense(SharedHousehold household, User payer, String title, ExpenseCategory category, BigDecimal amount,
            LocalDate date, LocalDateTime now) {
        this.household = household;
        this.paidBy = payer;
        this.createdAt = now;
        update(title, category, amount, date, now);
    }

    void update(String title, ExpenseCategory category, BigDecimal amount, LocalDate date, LocalDateTime now) {
        this.title = title;
        this.category = category;
        this.amount = amount;
        this.expenseDate = date;
        this.updatedAt = now;
    }

    UUID id() { return id; }
    SharedHousehold household() { return household; }
    UUID payerId() { return paidBy.getId(); }
    String title() { return title; }
    ExpenseCategory category() { return category; }
    BigDecimal amount() { return amount; }
    LocalDate expenseDate() { return expenseDate; }
    LocalDateTime createdAt() { return createdAt; }
    LocalDateTime updatedAt() { return updatedAt; }

    enum ExpenseCategory {
        RENT, ELECTRICITY, WATER, INTERNET, GROCERIES, OTHER
    }
}
