package ma.s7hab.backend.messaging;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ConversationParticipantRepository extends JpaRepository<ConversationParticipant, UUID> {

    String INBOX_VIEW = """
            select new ma.s7hab.backend.messaging.ConversationSummary(
                c.id, c.createdAt, c.updatedAt, participant.lastReadAt,
                l.id, l.title, l.status, listingOwner.id, listingOwner.status,
                otherUser.id, otherUser.firstName,
                latest.id, latest.content, latest.createdAt, latest.deletedAt,
                (select count(unread.id) from Message unread
                    where unread.conversation = c and unread.sender.id <> :userId
                    and unread.deletedAt is null and unread.createdAt > coalesce(participant.lastReadAt, participant.joinedAt))
            )
            from ConversationParticipant participant
            join participant.conversation c
            join c.listing l
            join l.owner listingOwner
            join ConversationParticipant other on other.conversation = c and other.user.id <> :userId
            join other.user otherUser
            left join Message latest on latest.conversation = c and latest.createdAt = c.updatedAt
            where participant.user.id = :userId
            """;

    @Query(value = INBOX_VIEW + " order by c.updatedAt desc, c.id desc",
            countQuery = "select count(p.id) from ConversationParticipant p where p.user.id = :userId")
    Page<ConversationSummary> findInbox(UUID userId, Pageable page);

    @Query(INBOX_VIEW + " and c.id = :id")
    Optional<ConversationSummary> findSummary(UUID userId, UUID id);

    boolean existsByConversation_IdAndUser_Id(UUID id, UUID userId);

    Optional<ConversationParticipant> findByConversation_IdAndUser_Id(UUID id, UUID userId);
}
