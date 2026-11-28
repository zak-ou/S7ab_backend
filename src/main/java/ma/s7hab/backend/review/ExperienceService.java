package ma.s7hab.backend.review;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.listing.ListingExperienceAccess;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class ExperienceService {

    private final ReviewAccess access;
    private final ExperienceRepository experiences;
    private final UserRepository users;
    private final ListingExperienceAccess listings;
    private final Clock clock;

    ExperienceService(ReviewAccess access, ExperienceRepository experiences, UserRepository users,
                      ListingExperienceAccess listings, Clock clock) {
        this.access = access;
        this.experiences = experiences;
        this.users = users;
        this.listings = listings;
        this.clock = clock;
    }

    @Transactional
    public ReviewDtos.ExperienceView propose(Jwt principal, ReviewDtos.ExperienceRequest request) {
        UUID actor = access.activeUser(principal);
        UUID other = request.participantId();
        if (actor.equals(other)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An experience needs two distinct participants.");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end date cannot precede the start date.");
        }

        // Messaging also locks the listing before inserting rows that reference the users.
        Listing listing = request.listingId() == null ? null
                : listings.findForProposal(request.listingId(), actor, other)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Related listing not found."));
        boolean actorFirst = actor.toString().compareTo(other.toString()) < 0;
        UUID firstId = actorFirst ? actor : other;
        UUID secondId = actorFirst ? other : actor;
        // The canonical first account serializes mutual proposals and overlapping dates.
        User first = users.findByIdForUpdate(firstId).filter(ExperienceService::active)
                .orElseThrow(ExperienceService::participantNotFound);
        User second = users.findByIdForUpdate(secondId).filter(ExperienceService::active)
                .orElseThrow(ExperienceService::participantNotFound);
        if (experiences.existsByFirst_IdAndSecond_IdAndStartDateAndEndDate(
                firstId, secondId, request.startDate(), request.endDate())
                || experiences.overlapping(firstId, secondId, request.startDate(), request.endDate(),
                       RoommateExperience.Status.CANCELLED) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An experience already covers these dates for this pair.");
        }
        return ReviewMapper.experience(experiences.save(new RoommateExperience(first, second, actor, listing,
                request.startDate(), request.endDate(), LocalDateTime.now(clock))));
    }

    public ReviewDtos.PageView<ReviewDtos.ExperienceView> mine(Jwt principal, ReviewDtos.PageQuery query) {
        return ReviewDtos.PageView.from(experiences.inbox(access.activeUser(principal), query.pageable())
                .map(ReviewMapper::experience));
    }

    public ReviewDtos.ExperienceView find(Jwt principal, UUID id) {
        return experiences.findForParticipant(id, access.activeUser(principal)).map(ReviewMapper::experience)
                .orElseThrow(ExperienceService::notFound);
    }

    @Transactional
    public ReviewDtos.ExperienceView confirm(Jwt principal, UUID id) {
        UUID actor = access.activeUser(principal);
        var experience = lock(id, actor);
        if (!experience.confirm(actor, LocalDateTime.now(clock))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This experience cannot be confirmed.");
        }
        return ReviewMapper.experience(experience);
    }

    @Transactional
    public ReviewDtos.ExperienceView complete(Jwt principal, UUID id) {
        UUID actor = access.activeUser(principal);
        var experience = lock(id, actor);
        if (!experience.complete(actor, LocalDate.now(clock), LocalDateTime.now(clock))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only a confirmed experience can be completed on or after its end date.");
        }
        return ReviewMapper.experience(experience);
    }

    @Transactional
    public ReviewDtos.ExperienceView cancel(Jwt principal, UUID id) {
        var experience = lock(id, access.activeUser(principal));
        if (!experience.cancel(LocalDateTime.now(clock))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A completed experience cannot be cancelled.");
        }
        return ReviewMapper.experience(experience);
    }

    private RoommateExperience lock(UUID id, UUID actor) {
        return experiences.lockForParticipant(id, actor).orElseThrow(ExperienceService::notFound);
    }

    private static boolean active(User user) {
        return user.getStatus() == User.Status.ACTIVE;
    }

    private static ResponseStatusException participantNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Participant not found.");
    }

    static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Roommate experience not found.");
    }
}
