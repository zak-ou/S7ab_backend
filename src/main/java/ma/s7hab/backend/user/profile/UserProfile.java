package ma.s7hab.backend.user.profile;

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
import ma.s7hab.backend.user.User;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "user_profiles")
public class UserProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    private User user;

    @Column(length = 1000)
    private String bio;

    @Column(nullable = false, length = 100)
    private String city;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "profile_type", nullable = false, length = 24)
    private ProfileType profileType;

    @Column(name = "profile_picture_key", length = 512)
    private String profilePictureKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected UserProfile() {
    }

    UserProfile(User user) {
        this.user = user;
    }

    void update(String bio, String city, ProfileType profileType, String profilePictureKey) {
        this.bio = bio;
        this.city = city.strip();
        this.profileType = profileType;
        this.profilePictureKey = profilePictureKey;
    }

    UUID id() {
        return id;
    }

    User user() {
        return user;
    }

    String bio() {
        return bio;
    }

    String city() {
        return city;
    }

    ProfileType profileType() {
        return profileType;
    }

    String profilePictureKey() {
        return profilePictureKey;
    }

    LocalDateTime createdAt() {
        return createdAt;
    }

    LocalDateTime updatedAt() {
        return updatedAt;
    }

    public enum ProfileType {
        STUDENT, INTERN, PROFESSIONAL
    }
}
