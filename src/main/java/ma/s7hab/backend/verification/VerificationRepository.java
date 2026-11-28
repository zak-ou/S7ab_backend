package ma.s7hab.backend.verification;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface VerificationRepository extends JpaRepository<VerificationDocument, UUID>,
        JpaSpecificationExecutor<VerificationDocument> {

    boolean existsByUser_IdAndStatus(UUID userId, VerificationDocument.Status status);

    boolean existsByUser_IdAndDocumentTypeAndStatus(UUID userId, VerificationDocument.DocumentType documentType,
                                                   VerificationDocument.Status status);

    Page<VerificationDocument> findByUser_Id(UUID userId, Pageable page);

    Optional<VerificationDocument> findByIdAndUser_Id(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from VerificationDocument d where d.id = :id")
    Optional<VerificationDocument> findByIdForUpdate(UUID id);
}
