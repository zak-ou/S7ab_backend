package ma.s7hab.backend.notifications;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface NotificationRepository extends JpaRepository<Notification, UUID> {
    Page<Notification> findByRecipient_Id(UUID recipient, Pageable page);
    long countByRecipient_IdAndReadFalse(UUID recipient);
    Optional<Notification> findByIdAndRecipient_Id(UUID id, UUID recipient);

    @Modifying
    @Query("update Notification n set n.read = true where n.recipient.id = :recipient and n.read = false")
    void markAllRead(UUID recipient);

    @Modifying
    @Query("delete from Notification n where n.recipient.id = :recipient")
    void deleteAllFor(UUID recipient);
}
