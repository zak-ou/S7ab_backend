package ma.s7hab.backend.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import ma.s7hab.backend.user.User;

@Entity
@Table(name = "settlements")
class Settlement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false, updatable = false)
    private SharedHousehold household;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payer_id", nullable = false, updatable = false)
    private User payer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receiver_id", nullable = false, updatable = false)
    private User receiver;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "settlement_date", nullable = false, updatable = false)
    private LocalDate settlementDate;

    @Column(name = "description", length = 500, updatable = false)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Settlement() {
    }

    Settlement(SharedHousehold household, User payer, User receiver, BigDecimal amount, LocalDate date,
               String description, LocalDateTime now) {
        this.household = household;
        this.payer = payer;
        this.receiver = receiver;
        this.amount = amount;
        this.settlementDate = date;
        this.description = description;
        this.createdAt = now;
    }

    UUID id() { return id; }
    UUID payerId() { return payer.getId(); }
    UUID receiverId() { return receiver.getId(); }
    BigDecimal amount() { return amount; }
    LocalDate settlementDate() { return settlementDate; }
    String description() { return description; }
    LocalDateTime createdAt() { return createdAt; }
}
