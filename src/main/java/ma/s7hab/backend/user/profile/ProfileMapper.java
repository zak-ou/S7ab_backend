package ma.s7hab.backend.user.profile;

final class ProfileMapper {

    private ProfileMapper() {
    }

    static ProfileDtos.PrivateProfile privateProfile(UserProfile profile) {
        return new ProfileDtos.PrivateProfile(profile.id(), profile.user().getId(), profile.bio(), profile.city(),
                profile.profileType(), profile.profilePictureKey(), profile.createdAt(), profile.updatedAt());
    }

    static ProfileDtos.PublicProfile publicProfile(UserProfile profile) {
        return new ProfileDtos.PublicProfile(profile.user().getId(), profile.user().getFirstName(), profile.bio(),
                profile.city(), profile.profileType());
    }

    static ProfileDtos.Preferences preferences(RoommatePreference preference) {
        return new ProfileDtos.Preferences(preference.id(), preference.budgetMin(), preference.budgetMax(),
                preference.preferredCity(), preference.smokingPreference(), preference.petsPreference(),
                preference.lifestylePreference(), preference.preferredNeighborhood(), preference.desiredMoveInDate(),
                preference.createdAt(), preference.updatedAt());
    }
}
