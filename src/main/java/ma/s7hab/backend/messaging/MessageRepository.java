package ma.s7hab.backend.messaging;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MessageRepository extends JpaRepository<Message, UUID> {

    Page<Message> findByConversation_IdOrderByCreatedAtDescIdDesc(UUID conversationId, Pageable page);

    Optional<Message> findByIdAndSender_Id(UUID id, UUID senderId);

    @Query("select m.conversation.id from Message m where m.id = :id and m.sender.id = :senderId")
    Optional<UUID> findOwnedConversationId(UUID id, UUID senderId);
}
