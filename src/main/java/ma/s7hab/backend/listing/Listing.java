package ma.s7hab.backend.listing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "listings")
public class Listing {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "listing_type", nullable = false, length = 24)
    private Type type;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "neighborhood", length = 120)
    private String neighborhood;

    @Column(name = "monthly_budget", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyBudget;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "gender_preference", nullable = false, length = 24)
    private GenderPreference genderPreference;

    @Column(name = "lifestyle_preferences", columnDefinition = "text")
    private String lifestylePreferences;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 24)
    private Lifestyle lifestyle;

    @Column(name = "pets_allowed", nullable = false)
    private boolean petsAllowed;

    @Column(name = "available_from", nullable = false)
    private LocalDate availableFrom;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 24)
    private Status status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Listing() {
    }

    public Listing(User owner, String title, String description, Type type, String city, String neighborhood,
                   BigDecimal monthlyBudget, GenderPreference genderPreference, String lifestylePreferences,
                   boolean petsAllowed, LocalDate availableFrom) {
        this.owner = owner;
        this.status = Status.DRAFT;
        update(title, description, type, city, neighborhood, monthlyBudget, genderPreference, lifestylePreferences,
                petsAllowed, availableFrom);
    }

    void update(String title, String description, Type type, String city, String neighborhood,
                BigDecimal monthlyBudget, GenderPreference genderPreference, String lifestylePreferences,
                boolean petsAllowed, LocalDate availableFrom) {
        this.title = title;
        this.description = description;
        this.type = type;
        this.city = city;
        this.neighborhood = neighborhood;
        this.monthlyBudget = monthlyBudget;
        this.genderPreference = genderPreference;
        this.lifestylePreferences = lifestylePreferences;
        this.petsAllowed = petsAllowed;
        this.availableFrom = availableFrom;
    }

    boolean changeStatus(Status next) {
        boolean allowed = status == next || switch (status) {
            case DRAFT, PAUSED -> next == Status.ACTIVE || next == Status.CLOSED;
            case ACTIVE -> next == Status.PAUSED || next == Status.CLOSED;
            case CLOSED -> false;
        };
        if (allowed) {
            status = next;
        }
        return allowed;
    }

    public UUID getId() {
        return id;
    }

    public User getOwner() {
        return owner;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Type getType() {
        return type;
    }

    public String getCity() {
        return city;
    }

    public String getNeighborhood() {
        return neighborhood;
    }

    public BigDecimal getMonthlyBudget() {
        return monthlyBudget;
    }

    public GenderPreference getGenderPreference() {
        return genderPreference;
    }

    public String getLifestylePreferences() {
        return lifestylePreferences;
    }

    public Lifestyle getLifestyle() {
        return lifestyle;
    }

    void setLifestyle(Lifestyle lifestyle) {
        this.lifestyle = lifestyle;
    }

    public boolean isPetsAllowed() {
        return petsAllowed;
    }

    public LocalDate getAvailableFrom() {
        return availableFrom;
    }

    public Status getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public enum Type {
        OFFER, LOOKING_FOR_ROOMMATE
    }

    public enum GenderPreference {
        ANY, WOMAN, MAN, NON_BINARY, OTHER
    }

    public enum Lifestyle {
        QUIET, SOCIAL
    }

    public enum Status {
        DRAFT, ACTIVE, PAUSED, CLOSED
    }
}
