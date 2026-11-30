package ma.s7hab.backend.searchalert;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.*;
import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.user.User;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "search_alerts")
class SearchAlert {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(length = 100)
    private String city;
    @Column(precision = 12, scale = 2)
    private BigDecimal minBudget;
    @Column(precision = 12, scale = 2)
    private BigDecimal maxBudget;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 30)
    private Listing.Type listingType;
    private LocalDate moveInDate;
    @Column(nullable = false)
    private boolean active;
    @Column(nullable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    protected SearchAlert() { }

    SearchAlert(User user, SearchAlertDtos.Write input, LocalDateTime now) {
        this.user = user;
        this.active = true;
        this.createdAt = now;
        update(input, now);
    }

    void update(SearchAlertDtos.Write input, LocalDateTime now) {
        name = input.name().strip();
        city = input.city() == null ? null : input.city().strip();
        minBudget = input.minBudget();
        maxBudget = input.maxBudget();
        listingType = input.listingType();
        moveInDate = input.moveInDate();
        updatedAt = now;
    }

    void setActive(boolean value, LocalDateTime now) {
        active = value;
        updatedAt = now;
    }

    UUID id() { return id; }
    UUID recipientId() { return user.getId(); }

    SearchAlertDtos.Item view() {
        return new SearchAlertDtos.Item(id, name, city, minBudget, maxBudget, listingType,
                moveInDate, active, createdAt, updatedAt);
    }
}
