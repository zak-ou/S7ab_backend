package ma.s7hab.backend.user.profile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.s7hab.backend.user.profile.RoommatePreference.LifestylePreference;
import ma.s7hab.backend.user.profile.RoommatePreference.PetsPreference;
import ma.s7hab.backend.user.profile.RoommatePreference.SmokingPreference;
import ma.s7hab.backend.user.profile.UserProfile.ProfileType;

final class ProfileDtos {

    private static final String CITY_PATTERN = "\\p{L}[\\p{L}\\p{M} .'’-]*";
    private static final String PROFILE_TYPES = "STUDENT|INTERN|PROFESSIONAL";
    private static final String KEY_PATTERN = "[A-Za-z0-9_-][A-Za-z0-9_.-]*(/[A-Za-z0-9_-][A-Za-z0-9_.-]*)*";

    private ProfileDtos() {
    }

    record PutProfileRequest(@Size(max = 1000) String bio,
                             @NotBlank @Size(max = 100) @Pattern(regexp = CITY_PATTERN) String city,
                             @NotNull @Pattern(regexp = PROFILE_TYPES) String profileType,
                             @Size(max = 512) @Pattern(regexp = KEY_PATTERN) String profilePictureKey) {

        @JsonAnySetter
        void rejectUnknownField(String field, Object ignored) {
            throw new IllegalArgumentException("Unknown profile field.");
        }
    }

    static final class PatchProfileRequest {

        @Size(max = 1000)
        private String bio;
        private boolean bioProvided;

        @JsonSetter(value = "city", nulls = Nulls.FAIL)
        @Size(max = 100)
        @Pattern(regexp = CITY_PATTERN)
        private String city;

        @JsonSetter(value = "profileType", nulls = Nulls.FAIL)
        @Pattern(regexp = PROFILE_TYPES)
        private String profileType;

        @Size(max = 512)
        @Pattern(regexp = KEY_PATTERN)
        private String profilePictureKey;
        private boolean pictureProvided;

        @JsonSetter("bio")
        void setBio(String bio) {
            this.bio = bio;
            bioProvided = true;
        }

        @JsonSetter("profilePictureKey")
        void setProfilePictureKey(String profilePictureKey) {
            this.profilePictureKey = profilePictureKey;
            pictureProvided = true;
        }

        @JsonAnySetter
        void rejectUnknownField(String field, Object ignored) {
            throw new IllegalArgumentException("Unknown profile field.");
        }

        @AssertTrue(message = "Provide at least one field to update")
        @JsonIgnore
        public boolean isChangePresent() {
            return bioProvided || pictureProvided || city != null || profileType != null;
        }

        void applyTo(UserProfile profile) {
            profile.update(bioProvided ? bio : profile.bio(), city != null ? city : profile.city(),
                    profileType != null ? ProfileType.valueOf(profileType) : profile.profileType(),
                    pictureProvided ? profilePictureKey : profile.profilePictureKey());
        }
    }

    record PutPreferencesRequest(
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal budgetMin,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal budgetMax,
            @NotBlank @Size(max = 100) @Pattern(regexp = CITY_PATTERN) String preferredCity,
            @NotNull @Pattern(regexp = "ANY|SMOKE_FREE|SMOKING_ALLOWED") String smokingPreference,
            @NotNull @Pattern(regexp = "ANY|PET_FREE|PET_FRIENDLY") String petsPreference,
            @NotNull @Pattern(regexp = "ANY|QUIET|SOCIAL") String lifestylePreference,
            @Size(max = 120) @Pattern(regexp = "\\p{L}[\\p{L}\\p{M}\\p{N} .'’-]*") String preferredNeighborhood,
            LocalDate desiredMoveInDate) {

        @AssertTrue(message = "budgetMin must be less than or equal to budgetMax")
        @JsonIgnore
        public boolean isBudgetRangeValid() {
            return budgetMin == null || budgetMax == null || budgetMin.compareTo(budgetMax) <= 0;
        }

        @JsonAnySetter
        void rejectUnknownField(String field, Object ignored) {
            throw new IllegalArgumentException("Unknown preferences field.");
        }
    }

    record PrivateProfile(UUID id, UUID userId, String bio, String city, ProfileType profileType,
                          String profilePictureKey, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    record PublicProfile(UUID userId, String firstName, String bio, String city, ProfileType profileType) {
    }

    record Preferences(UUID id, BigDecimal budgetMin, BigDecimal budgetMax, String preferredCity,
                       SmokingPreference smokingPreference, PetsPreference petsPreference,
                       LifestylePreference lifestylePreference, String preferredNeighborhood, LocalDate desiredMoveInDate,
                       LocalDateTime createdAt, LocalDateTime updatedAt) {
    }
}
