package ma.s7hab.backend.verification;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.UUID;

import ma.s7hab.backend.common.storage.BinaryStorage;
import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import ma.s7hab.backend.verification.VerificationDocument.DocumentType;
import ma.s7hab.backend.verification.VerificationDocument.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class VerificationService {

    private static final Logger log = LoggerFactory.getLogger(VerificationService.class);
    boolean isVerified(UUID id) {
        return users.existsByIdAndStatus(id, User.Status.ACTIVE)
                && documents.existsByUser_IdAndStatus(id, Status.APPROVED);
    }

    private final ApplicationEventPublisher events;
    private final UserRepository users;
    private final VerificationRepository documents;
    private final BinaryStorage storage;
    private final VerificationFileValidator files;

    VerificationService(UserRepository users, VerificationRepository documents,
                        @Qualifier("verificationStorage") BinaryStorage storage, VerificationFileValidator files, ApplicationEventPublisher events) {
        this.events = events;
        this.users = users;
        this.documents = documents;
        this.storage = storage;
        this.files = files;
    }

    @Transactional
    public VerificationDtos.OwnerView submit(Jwt principal, String requestedType, MultipartFile file) {
        User owner = users.findByIdForUpdate(subject(principal)).filter(VerificationService::active)
                .orElseThrow(VerificationService::unauthorized);
        DocumentType type = submissionType(requestedType);
        if (documents.existsByUser_IdAndStatus(owner.getId(), Status.PENDING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A verification request is already pending.");
        }
        if (documents.existsByUser_IdAndDocumentTypeAndStatus(owner.getId(), type, Status.APPROVED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This document type has already been approved.");
        }
        var validated = files.validate(file);
        String key = UUID.randomUUID() + "." + validated.extension();
        try {
            storage.store(key, validated.bytes());
        } catch (IOException failure) {
            log.warn("Could not persist a verification document.");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Document storage is unavailable.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int state) {
                if (state == STATUS_ROLLED_BACK) {
                    try {
                        storage.delete(key);
                    } catch (IOException failure) {
                        log.warn("Could not clean up a verification document after a rollback.");
                    }
                }
            }
        });
        return VerificationMapper.owner(documents.saveAndFlush(
                new VerificationDocument(owner, type, key, validated.contentType())));
    }

    public VerificationDtos.PageView<VerificationDtos.OwnerView> mine(Jwt principal, VerificationDtos.PageQuery query) {
        return VerificationDtos.PageView.from(documents.findByUser_Id(activeUserId(principal), query.pageable())
                .map(VerificationMapper::owner));
    }

    public VerificationDtos.OwnerView mine(Jwt principal, UUID id) {
        return documents.findByIdAndUser_Id(id, activeUserId(principal)).map(VerificationMapper::owner)
                .orElseThrow(VerificationService::notFound);
    }

    public VerificationDtos.PageView<VerificationDtos.AdminView> inbox(Jwt principal, VerificationDtos.AdminQuery filter) {
        requireAdmin(principal);
        Specification<VerificationDocument> specification = Specification.unrestricted();
        if (filter.status() != null) {
            Status status = Status.valueOf(filter.status());
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (filter.documentType() != null) {
            DocumentType type = DocumentType.valueOf(filter.documentType());
            specification = specification.and((root, query, cb) -> cb.equal(root.get("documentType"), type));
        }
        return VerificationDtos.PageView.from(documents.findAll(specification, filter.pageable())
                .map(VerificationMapper::admin));
    }

    public Download download(Jwt principal, UUID id) {
        requireAdmin(principal);
        VerificationDocument document = documents.findById(id).orElseThrow(VerificationService::notFound);
        if (document.contentType() == null) {
            throw notFound();
        }
        Resource content = storage.find(document.getStorageKey()).orElseThrow(VerificationService::notFound);
        boolean png = "image/png".equals(document.contentType());
        return new Download(content, png ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG,
                "verification-" + id + (png ? ".png" : ".jpg"));
    }

    @Transactional
    public VerificationDtos.AdminView approve(Jwt principal, UUID id) {
        return review(requireAdmin(principal), id, null);
    }

    @Transactional
    public VerificationDtos.AdminView reject(Jwt principal, UUID id, String reason) {
        User reviewer = requireAdmin(principal);
        String normalized = reason == null ? "" : reason.strip();
        if (normalized.length() < 10 || normalized.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The rejection reason must contain 10 to 500 characters.");
        }
        return review(reviewer, id, normalized);
    }

    private VerificationDtos.AdminView review(User reviewer, UUID id, String reason) {
        VerificationDocument document = documents.findByIdForUpdate(id).orElseThrow(VerificationService::notFound);
        if (reviewer.getId().equals(document.getUser().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot review your own document.");
        }
        if (document.getStatus() != Status.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending verification requests can be reviewed.");
        }
        document.review(reviewer, reason, LocalDateTime.now());
        UUID ownerId = document.getUser().getId();
        if (reason == null) {
            events.publishEvent(new VerificationApprovedEvent(ownerId));
        } else {
            events.publishEvent(new VerificationRejectedEvent(ownerId));
        }
        return VerificationMapper.admin(document);
    }

    private User requireAdmin(Jwt principal) {
        User user = users.findWithRolesById(subject(principal)).filter(VerificationService::active)
                .orElseThrow(VerificationService::unauthorized);
        if (user.getRoles().stream().noneMatch(role -> "ADMIN".equals(role.getName()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required.");
        }
        return user;
    }

    private UUID activeUserId(Jwt principal) {
        UUID id = subject(principal);
        if (!users.existsByIdAndStatus(id, User.Status.ACTIVE)) {
            throw unauthorized();
        }
        return id;
    }

    private static UUID subject(Jwt principal) {
        if (principal == null) {
            throw unauthorized();
        }
        return UUID.fromString(principal.getSubject());
    }

    private static boolean active(User user) {
        return user.getStatus() == User.Status.ACTIVE;
    }

    private static DocumentType submissionType(String value) {
        return switch (value) {
            case "STUDENT_CARD" -> DocumentType.STUDENT_CARD;
            case "INTERNSHIP_CONTRACT" -> DocumentType.INTERNSHIP_CONTRACT;
            case "EMPLOYMENT_PROOF" -> DocumentType.EMPLOYMENT_PROOF;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported verification document type.");
        };
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Verification document not found.");
    }

    record Download(Resource content, MediaType mediaType, String filename) {
    }
}
