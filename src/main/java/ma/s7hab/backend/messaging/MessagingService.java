package ma.s7hab.backend.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ma.s7hab.backend.listing.ListingMessagingAccess;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class MessagingService {

    private final ApplicationEventPublisher events;
    private final UserRepository users;
    private final ListingMessagingAccess listings;
    private final ConversationRepository conversations;
    private final ConversationParticipantRepository participants;
    private final MessageRepository messages;

    MessagingService(UserRepository users, ListingMessagingAccess listings, ConversationRepository conversations,
                     ConversationParticipantRepository participants, MessageRepository messages, ApplicationEventPublisher events) {
        this.events = events;
        this.users = users;
        this.listings = listings;
        this.conversations = conversations;
        this.participants = participants;
        this.messages = messages;
    }

    @Transactional
    public StartResult start(Jwt principal, MessagingDtos.StartConversation request) {
        UUID actor = activeUserId(principal);
        if (actor.equals(request.recipientId())) {
            throw selfConversation();
        }

        // The listing lock also serializes status changes and competing requests for the same pair.
        var listing = listings.findActiveForUpdate(request.listingId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing not found."));
        UUID ownerId = listing.getOwner().getId();
        UUID recipient = request.recipientId() == null ? ownerId : request.recipientId();
        if (actor.equals(recipient)) {
            throw selfConversation();
        }
        if ((!actor.equals(ownerId) && !recipient.equals(ownerId))
                || !users.existsByIdAndStatus(recipient, User.Status.ACTIVE)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient not found for this listing.");
        }

        var pair = Conversation.ParticipantPair.of(actor, recipient);
        var existing = conversations.findByListing_IdAndFirstUserIdAndSecondUserId(
                listing.getId(), pair.first(), pair.second());
        if (existing.isPresent()) {
            return new StartResult(summary(actor, existing.get().id()), false);
        }

        Conversation created = conversations.save(new Conversation(listing, pair, Instant.now()));
        participants.saveAll(List.of(
                new ConversationParticipant(created, users.getReferenceById(pair.first()), 1),
                new ConversationParticipant(created, users.getReferenceById(pair.second()), 2)));
        return new StartResult(summary(actor, created.id()), true);
    }

    public MessagingDtos.PageResult<MessagingDtos.ConversationResponse> inbox(Jwt principal, MessagingDtos.PageQuery query) {
        UUID actor = activeUserId(principal);
        return MessagingDtos.PageResult.from(participants.findInbox(actor, query.pageable())
                .map(row -> MessagingMapper.conversation(row, actor)));
    }

    public MessagingDtos.ConversationResponse conversation(Jwt principal, UUID id) {
        return summary(activeUserId(principal), id);
    }

    public MessagingDtos.PageResult<MessagingDtos.MessageResponse> history(Jwt principal, UUID id,
                                                                          MessagingDtos.PageQuery query) {
        UUID actor = activeUserId(principal);
        if (!participants.existsByConversation_IdAndUser_Id(id, actor)) {
            throw conversationNotFound();
        }
        return MessagingDtos.PageResult.from(messages.findByConversation_IdOrderByCreatedAtDescIdDesc(id, query.pageable())
                .map(MessagingMapper::message));
    }

    @Transactional
    public MessagingDtos.MessageResponse send(Jwt principal, UUID id, MessagingDtos.WriteMessage request) {
        UUID actor = activeUserId(principal);
        Conversation conversation = requireLockedConversation(id, actor);
        Instant timestamp = conversation.recordMessage(Instant.now());
        var message = new Message(conversation, users.getReferenceById(actor), request.content().strip(), timestamp);
        var result = MessagingMapper.message(messages.save(message));
        events.publishEvent(new MessageSentEvent(id, conversation.otherParticipant(actor)));
        return result;
    }

    @Transactional
    public MessagingDtos.MessageResponse edit(Jwt principal, UUID id, MessagingDtos.WriteMessage request) {
        Message message = requireOwnedMessageForUpdate(id, activeUserId(principal));
        if (message.deletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A deleted message cannot be edited.");
        }
        message.edit(request.content().strip(), Instant.now());
        return MessagingMapper.message(message);
    }

    @Transactional
    public void delete(Jwt principal, UUID id) {
        requireOwnedMessageForUpdate(id, activeUserId(principal)).delete(Instant.now());
    }

    @Transactional
    public MessagingDtos.ReadResponse markRead(Jwt principal, UUID id) {
        UUID actor = activeUserId(principal);
        Conversation conversation = requireLockedConversation(id, actor);
        var participant = participants.findByConversation_IdAndUser_Id(id, actor)
                .orElseThrow(MessagingService::conversationNotFound);
        return new MessagingDtos.ReadResponse(participant.markRead(conversation.updatedAt()));
    }

    private MessagingDtos.ConversationResponse summary(UUID actor, UUID id) {
        return participants.findSummary(actor, id).map(row -> MessagingMapper.conversation(row, actor))
                .orElseThrow(MessagingService::conversationNotFound);
    }

    private Conversation requireLockedConversation(UUID id, UUID actor) {
        return conversations.findForParticipantForUpdate(id, actor).orElseThrow(MessagingService::conversationNotFound);
    }

    private Message requireOwnedMessageForUpdate(UUID id, UUID actor) {
        UUID conversationId = messages.findOwnedConversationId(id, actor).orElseThrow(MessagingService::messageNotFound);
        requireLockedConversation(conversationId, actor);
        return messages.findByIdAndSender_Id(id, actor).orElseThrow(MessagingService::messageNotFound);
    }

    private UUID activeUserId(Jwt principal) {
        if (principal == null) {
            throw unauthorized();
        }
        UUID actor = UUID.fromString(principal.getSubject());
        if (!users.existsByIdAndStatus(actor, User.Status.ACTIVE)) {
            throw unauthorized();
        }
        return actor;
    }

    private static ResponseStatusException selfConversation() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot start a conversation with yourself.");
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private static ResponseStatusException conversationNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found.");
    }

    private static ResponseStatusException messageNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found.");
    }

    record StartResult(MessagingDtos.ConversationResponse conversation, boolean created) {
    }
}
