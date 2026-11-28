package ma.s7hab.backend.user.profile;

import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import ma.s7hab.backend.user.profile.RoommatePreference.LifestylePreference;
import ma.s7hab.backend.user.profile.RoommatePreference.PetsPreference;
import ma.s7hab.backend.user.profile.RoommatePreference.SmokingPreference;
import ma.s7hab.backend.user.profile.UserProfile.ProfileType;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class ProfileService {

    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final RoommatePreferenceRepository preferences;

    ProfileService(UserRepository users, UserProfileRepository profiles, RoommatePreferenceRepository preferences) {
        this.users = users;
        this.profiles = profiles;
        this.preferences = preferences;
    }

    public ProfileDtos.PrivateProfile ownProfile(Jwt principal) {
        return ProfileMapper.privateProfile(requireProfile(activeOwner(principal, false).getId()));
    }

    public ProfileDtos.PublicProfile publicProfile(UUID userId) {
        return profiles.findByUser_IdAndUser_Status(userId, User.Status.ACTIVE)
                .map(ProfileMapper::publicProfile)
                .orElseThrow(ProfileService::profileNotFound);
    }

    @Transactional
    public WriteResult<ProfileDtos.PrivateProfile> putProfile(Jwt principal, ProfileDtos.PutProfileRequest request) {
        User owner = activeOwner(principal, true);
        var existing = profiles.findByUser_Id(owner.getId());
        UserProfile profile = existing.orElseGet(() -> new UserProfile(owner));
        profile.update(request.bio(), request.city(), ProfileType.valueOf(request.profileType()), request.profilePictureKey());
        return new WriteResult<>(ProfileMapper.privateProfile(profiles.saveAndFlush(profile)), existing.isEmpty());
    }

    @Transactional
    public ProfileDtos.PrivateProfile patchProfile(Jwt principal, ProfileDtos.PatchProfileRequest request) {
        UserProfile profile = requireProfile(activeOwner(principal, true).getId());
        request.applyTo(profile);
        return ProfileMapper.privateProfile(profiles.saveAndFlush(profile));
    }

    public ProfileDtos.Preferences ownPreferences(Jwt principal) {
        UserProfile profile = requireProfile(activeOwner(principal, false).getId());
        return preferences.findByProfile_Id(profile.id())
                .map(ProfileMapper::preferences)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Roommate preferences not found."));
    }

    @Transactional
    public WriteResult<ProfileDtos.Preferences> putPreferences(Jwt principal, ProfileDtos.PutPreferencesRequest request) {
        UserProfile profile = requireProfile(activeOwner(principal, true).getId());
        var existing = preferences.findByProfile_Id(profile.id());
        RoommatePreference preference = existing.orElseGet(() -> new RoommatePreference(profile));
        preference.update(request.budgetMin(), request.budgetMax(), request.preferredCity(),
                SmokingPreference.valueOf(request.smokingPreference()), PetsPreference.valueOf(request.petsPreference()),
                LifestylePreference.valueOf(request.lifestylePreference()), request.preferredNeighborhood(),
                request.desiredMoveInDate());
        return new WriteResult<>(ProfileMapper.preferences(preferences.saveAndFlush(preference)), existing.isEmpty());
    }

    private User activeOwner(Jwt principal, boolean forUpdate) {
        if (principal == null) {
            throw unauthorized();
        }
        UUID userId = UUID.fromString(principal.getSubject());
        // Lock the parent row even for initial creation, when there is no profile row yet.
        var owner = forUpdate ? users.findByIdForUpdate(userId) : users.findById(userId);
        return owner.filter(user -> user.getStatus() == User.Status.ACTIVE).orElseThrow(ProfileService::unauthorized);
    }

    private UserProfile requireProfile(UUID userId) {
        return profiles.findByUser_Id(userId).orElseThrow(ProfileService::profileNotFound);
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private static ResponseStatusException profileNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found.");
    }

    record WriteResult<T>(T body, boolean created) {
    }
}
