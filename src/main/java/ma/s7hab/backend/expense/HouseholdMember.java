package ma.s7hab.backend.expense;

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
@Table(name = "household_members")
class HouseholdMember {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false, updatable = false)
    private SharedHousehold household;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", nullable = false, length = 16, updatable = false)
    private HouseholdRole role;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 16)
    private MembershipStatus status;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private LocalDateTime joinedAt;

    protected HouseholdMember() {
    }

    HouseholdMember(SharedHousehold household, User user, HouseholdRole role, LocalDateTime now) {
        this.household = household;
        this.user = user;
        this.role = role;
        this.status = MembershipStatus.ACTIVE;
        this.joinedAt = now;
    }

    void leave() {
        status = MembershipStatus.LEFT;
    }

    UUID id() { return id; }
    SharedHousehold household() { return household; }
    User user() { return user; }
    HouseholdRole role() { return role; }
    MembershipStatus status() { return status; }
    LocalDateTime joinedAt() { return joinedAt; }

    enum HouseholdRole {
        ADMIN, MEMBER
    }

    enum MembershipStatus {
        ACTIVE, LEFT
    }
}
