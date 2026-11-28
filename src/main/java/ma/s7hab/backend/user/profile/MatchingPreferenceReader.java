package ma.s7hab.backend.user.profile;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

@Component
public class MatchingPreferenceReader {

    private final RoommatePreferenceRepository preferences;

    MatchingPreferenceReader(RoommatePreferenceRepository preferences) {
        this.preferences = preferences;
    }

    public Optional<MatchingPreferences> findByUserId(UUID userId) {
        return preferences.findMatchingPreferencesByUserId(userId);
    }
}
