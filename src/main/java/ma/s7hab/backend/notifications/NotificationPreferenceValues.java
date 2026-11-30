package ma.s7hab.backend.notifications;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;

record NotificationPreferenceValues(
        @NotNull Boolean messagesEnabled,
        @NotNull Boolean visitsEnabled,
        @NotNull Boolean verificationEnabled,
        @NotNull Boolean reviewsEnabled,
        @NotNull Boolean expensesEnabled,
        @NotNull Boolean favoritesEnabled,
        Boolean searchAlertsEnabled
) {
    @JsonAnySetter
    void rejectUnknownField(String field, Object ignored) {
        throw new IllegalArgumentException("Unknown notification preference.");
    }

    boolean allows(NotificationType type) {
        return switch (type) {
            case MESSAGE_RECEIVED -> messagesEnabled;
            case VISIT_REQUEST -> visitsEnabled;
            case VERIFICATION_APPROVED, VERIFICATION_REJECTED -> verificationEnabled;
            case NEW_REVIEW -> reviewsEnabled;
            case NEW_EXPENSE, EXPENSE_SETTLEMENT -> expensesEnabled;
            case LISTING_FAVORITED -> favoritesEnabled;
            case SEARCH_ALERT_MATCH -> !Boolean.FALSE.equals(searchAlertsEnabled);
            case ACCOUNT_SECURITY -> true;
        };
    }
}
