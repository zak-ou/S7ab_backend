package ma.s7hab.backend.messaging;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByListing_IdAndFirstUserIdAndSecondUserId(UUID listingId, UUID first, UUID second);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from Conversation c where c.id = :id and exists (
                select 1 from ConversationParticipant p where p.conversation = c and p.user.id = :userId
            )
            """)
    Optional<Conversation> findForParticipantForUpdate(UUID id, UUID userId);
}
