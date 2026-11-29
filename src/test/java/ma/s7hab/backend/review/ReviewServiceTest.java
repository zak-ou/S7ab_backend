package ma.s7hab.backend.review;


import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReviewServiceTest {

    @Test
    void anUnrelatedOrNonexistentExperienceCannotProduceAReview() {
        var access = mock(ReviewAccess.class);
        var experiences = mock(ExperienceRepository.class);
        var reviews = mock(ReviewRepository.class);
        var users = mock(UserRepository.class);
        var service = new ReviewService(access, users, experiences, reviews, mock(ReviewReportRepository.class),
                mock(ReviewModerationRepository.class), Clock.systemUTC(), mock(ApplicationEventPublisher.class));
        UUID actor = UUID.randomUUID();
        UUID experience = UUID.randomUUID();
        var principal = Jwt.withTokenValue("token").header("alg", "HS256").subject(actor.toString()).build();
        when(access.activeUser(principal)).thenReturn(actor);
        when(experiences.lockForParticipant(experience, actor)).thenReturn(Optional.empty());

        var error = assertThrows(ResponseStatusException.class, () -> service.create(principal, UUID.randomUUID(),
                new ReviewDtos.CreateReview(experience, BigDecimal.valueOf(5), null)));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(users, reviews);
    }

    @Test
    void selfReviewIsRejectedBeforeLookingUpExperienceOrTarget() {
        var access = mock(ReviewAccess.class);
        var experiences = mock(ExperienceRepository.class);
        var reviews = mock(ReviewRepository.class);
        var users = mock(UserRepository.class);
        var service = new ReviewService(access, users, experiences, reviews, mock(ReviewReportRepository.class),
                mock(ReviewModerationRepository.class), Clock.systemUTC(), mock(ApplicationEventPublisher.class));
        var actor = UUID.randomUUID();
        var principal = Jwt.withTokenValue("token").header("alg", "HS256").subject(actor.toString()).build();
        when(access.activeUser(principal)).thenReturn(actor);

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class, () -> service.create(
                principal, actor, new ReviewDtos.CreateReview(UUID.randomUUID(), BigDecimal.valueOf(5), null))).getStatusCode());
        verifyNoInteractions(users, experiences, reviews);
    }
}
