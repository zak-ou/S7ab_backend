package ma.s7hab.backend.common.util;

public final class ApiPaths {

    public static final String V1 = "/api/v1";
    public static final String AUTH = V1 + "/auth";
    public static final String MY_PROFILE = V1 + "/users/me/profile";
    public static final String MY_PREFERENCES = V1 + "/users/me/preferences";
    public static final String PUBLIC_VERIFICATION_STATUS = V1 + "/users/{id:[0-9a-fA-F-]{36}}/verification-status";
    public static final String PUBLIC_PROFILE = V1 + "/users/{id:[0-9a-fA-F-]{36}}/profile";
    public static final String LISTINGS = V1 + "/listings";
    public static final String LISTING_SEARCH = LISTINGS + "/search";
    public static final String LISTING = LISTINGS + "/{id}";
    public static final String LISTING_COMPATIBILITY = LISTING + "/compatibility";
    public static final String MY_RECOMMENDATIONS = V1 + "/users/me/recommendations";
    public static final String LISTING_IMAGES = LISTING + "/images";
    public static final String LISTING_IMAGE = LISTING_IMAGES + "/{imageId}";
    public static final String MY_FAVORITES = V1 + "/users/me/favorites";
    public static final String MY_LISTINGS = V1 + "/users/me/listings";
    public static final String CONVERSATIONS = V1 + "/conversations";
    public static final String CONVERSATION = CONVERSATIONS + "/{id}";
    public static final String CONVERSATION_MESSAGES = CONVERSATION + "/messages";
    public static final String MESSAGE = V1 + "/messages/{id}";
    public static final String VERIFICATIONS = V1 + "/verifications";
    public static final String MY_VERIFICATIONS = VERIFICATIONS + "/me";
    public static final String ADMIN_VERIFICATIONS = V1 + "/admin/verifications";
    public static final String EXPERIENCES = V1 + "/roommate-experiences";
    public static final String EXPERIENCE = EXPERIENCES + "/{id}";
    public static final String USER_REVIEWS = V1 + "/users/{id:[0-9a-fA-F-]{36}}/reviews";
    public static final String MY_REVIEWS = V1 + "/users/me/reviews";
    public static final String REVIEW = V1 + "/reviews/{id}";
    public static final String ADMIN_REVIEWS = V1 + "/admin/reviews";
    public static final String HOUSEHOLDS = V1 + "/households";
    public static final String HOUSEHOLD = HOUSEHOLDS + "/{id}";
    public static final String HOUSEHOLD_MEMBERS = HOUSEHOLD + "/members";
    public static final String HOUSEHOLD_EXPENSES = HOUSEHOLD + "/expenses";
    public static final String HOUSEHOLD_SETTLEMENTS = HOUSEHOLD + "/settlements";
    public static final String EXPENSES = V1 + "/expenses";
    public static final String EXPENSE = EXPENSES + "/{id}";
    public static final String NOTIFICATION_PREFERENCES = V1 + "/notification-preferences";
    public static final String SEARCH_ALERTS = V1 + "/search-alerts";
    public static final String NOTIFICATIONS = V1 + "/notifications";
    public static final String HEALTH = V1 + "/health";

    private ApiPaths() {
    }
}
