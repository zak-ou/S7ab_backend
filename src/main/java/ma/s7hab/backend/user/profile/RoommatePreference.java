package ma.s7hab.backend.user.profile;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "roommate_preferences")
public class RoommatePreference {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false, unique = true, updatable = false)
    private UserProfile profile;

    @Column(name = "budget_min", nullable = false, precision = 12, scale = 2)
    private BigDecimal budgetMin;

    @Column(name = "budget_max", nullable = false, precision = 12, scale = 2)
    private BigDecimal budgetMax;

    @Column(name = "preferred_city", nullable = false, length = 100)
    private String preferredCity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "smoking_preference", nullable = false, length = 24)
    private SmokingPreference smokingPreference;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "pets_preference", nullable = false, length = 24)
    private PetsPreference petsPreference;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "lifestyle_preference", nullable = false, length = 24)
    private LifestylePreference lifestylePreference;

    @Column(name = "preferred_neighborhood", length = 120)
    private String preferredNeighborhood;

    @Column(name = "desired_move_in_date")
    private LocalDate desiredMoveInDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected RoommatePreference() {
    }

    RoommatePreference(UserProfile profile) {
        this.profile = profile;
    }

    void update(BigDecimal budgetMin, BigDecimal budgetMax, String preferredCity,
                SmokingPreference smokingPreference, PetsPreference petsPreference,
                LifestylePreference lifestylePreference, String preferredNeighborhood, LocalDate desiredMoveInDate) {
        this.budgetMin = budgetMin;
        this.budgetMax = budgetMax;
        this.preferredCity = preferredCity.strip();
        this.smokingPreference = smokingPreference;
        this.petsPreference = petsPreference;
        this.lifestylePreference = lifestylePreference;
        this.preferredNeighborhood = preferredNeighborhood == null ? null : preferredNeighborhood.strip();
        this.desiredMoveInDate = desiredMoveInDate;
    }

    UUID id() {
        return id;
    }

    BigDecimal budgetMin() {
        return budgetMin;
    }

    BigDecimal budgetMax() {
        return budgetMax;
    }

    String preferredCity() {
        return preferredCity;
    }

    SmokingPreference smokingPreference() {
        return smokingPreference;
    }

    PetsPreference petsPreference() {
        return petsPreference;
    }

    LifestylePreference lifestylePreference() {
        return lifestylePreference;
    }

    String preferredNeighborhood() {
        return preferredNeighborhood;
    }

    LocalDate desiredMoveInDate() {
        return desiredMoveInDate;
    }

    LocalDateTime createdAt() {
        return createdAt;
    }

    LocalDateTime updatedAt() {
        return updatedAt;
    }

    public enum SmokingPreference {
        ANY, SMOKE_FREE, SMOKING_ALLOWED
    }

    public enum PetsPreference {
        ANY, PET_FREE, PET_FRIENDLY
    }

    public enum LifestylePreference {
        ANY, QUIET, SOCIAL
    }
}
