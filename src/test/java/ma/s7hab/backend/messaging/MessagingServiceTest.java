package ma.s7hab.backend.messaging;


import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.listing.Listing;
import ma.s7hab.backend.listing.ListingMessagingAccess;
import ma.s7hab.backend.user.User;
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

class MessagingServiceTest {

    @Test
    void anOutsiderCannotWriteToAConversation() {
        var users = mock(UserRepository.class);
        var conversations = mock(ConversationRepository.class);
        var participants = mock(ConversationParticipantRepository.class);
        var messages = mock(MessageRepository.class);
        var service = new MessagingService(users, mock(ListingMessagingAccess.class), conversations, participants, messages, mock(ApplicationEventPublisher.class));
        UUID actor = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        when(users.existsByIdAndStatus(actor, User.Status.ACTIVE)).thenReturn(true);
        when(conversations.findForParticipantForUpdate(conversation, actor)).thenReturn(Optional.empty());
        Jwt principal = Jwt.withTokenValue("token").header("alg", "HS256").subject(actor.toString()).build();

        var exception = assertThrows(ResponseStatusException.class,
                () -> service.send(principal, conversation, new MessagingDtos.WriteMessage("Hello")));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(messages, participants);
    }

    @Test
    void messagesAdvanceTheWatermarkEvenIfTheClockRepeatsOrMovesBackwards() {
        var pair = Conversation.ParticipantPair.of(UUID.randomUUID(), UUID.randomUUID());
        var now = Instant.parse("2026-11-28T12:00:00.123456789Z");
        var conversation = new Conversation(mock(Listing.class), pair, now);

        Instant first = conversation.recordMessage(now);
        Instant second = conversation.recordMessage(now.minusSeconds(10));
        assertEquals(now.truncatedTo(ChronoUnit.MICROS).plus(1, ChronoUnit.MICROS), first);
        assertEquals(first.plus(1, ChronoUnit.MICROS), second);
    }

    @Test
    void historyForAnOutsiderNeverLoadsMessages() {
        var users = mock(UserRepository.class);
        var participants = mock(ConversationParticipantRepository.class);
        var messages = mock(MessageRepository.class);
        var service = new MessagingService(users, mock(ListingMessagingAccess.class),
                mock(ConversationRepository.class), participants, messages, mock(ApplicationEventPublisher.class));
        var actor = UUID.randomUUID();
        var conversation = UUID.randomUUID();
        when(users.existsByIdAndStatus(actor, User.Status.ACTIVE)).thenReturn(true);
        var principal = Jwt.withTokenValue("token").header("alg", "HS256").subject(actor.toString()).build();

        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.history(principal, conversation, new MessagingDtos.PageQuery(1, 20))).getStatusCode());
        verifyNoInteractions(messages);
    }
}
