package ma.s7hab.backend.expense;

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
@Table(name = "shared_households")
class SharedHousehold {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected SharedHousehold() {
    }

    SharedHousehold(String name, User creator, LocalDateTime now) {
        this.name = name;
        this.createdBy = creator;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void markUpdated(LocalDateTime now) {
        updatedAt = now;
    }

    UUID id() { return id; }
    String name() { return name; }
    UUID creatorId() { return createdBy.getId(); }
    LocalDateTime createdAt() { return createdAt; }
    LocalDateTime updatedAt() { return updatedAt; }
}
