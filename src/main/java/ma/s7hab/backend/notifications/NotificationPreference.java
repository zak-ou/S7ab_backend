package ma.s7hab.backend.notifications;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import ma.s7hab.backend.user.User;

@Entity
@Table(name = "notification_preferences")
class NotificationPreference {
    @Id
    @Column(name = "user_id")
    private UUID userId;
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private boolean messagesEnabled = true;
    @Column(nullable = false)
    private boolean visitsEnabled = true;
    @Column(nullable = false)
    private boolean verificationEnabled = true;
    @Column(nullable = false)
    private boolean reviewsEnabled = true;
    @Column(nullable = false)
    private boolean expensesEnabled = true;
    @Column(nullable = false)
    private boolean favoritesEnabled = true;

    @Column(nullable = false)
    private boolean searchAlertsEnabled = true;

    protected NotificationPreference() { }

    NotificationPreference(User user) {
        this.user = user;
    }

    void update(NotificationPreferenceValues values) {
        messagesEnabled = values.messagesEnabled();
        visitsEnabled = values.visitsEnabled();
        verificationEnabled = values.verificationEnabled();
        reviewsEnabled = values.reviewsEnabled();
        expensesEnabled = values.expensesEnabled();
        favoritesEnabled = values.favoritesEnabled();
        if (values.searchAlertsEnabled() != null) searchAlertsEnabled = values.searchAlertsEnabled();
    }

    UUID userId() { return userId; }

    NotificationPreferenceValues view() {
        return new NotificationPreferenceValues(messagesEnabled, visitsEnabled, verificationEnabled,
                reviewsEnabled, expensesEnabled, favoritesEnabled, searchAlertsEnabled);
    }
}
