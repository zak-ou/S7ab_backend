package ma.s7hab.backend.verification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class VerificationDtos {

    static final String SUBMISSION_TYPES = "STUDENT_CARD|INTERNSHIP_CONTRACT|EMPLOYMENT_PROOF";

    private VerificationDtos() {
    }

    record PageQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size) {

        PageRequest pageable() {
            return PageRequest.of(page == null ? 0 : page, size == null ? 20 : size,
                    Sort.by(Sort.Direction.DESC, "submittedAt").and(Sort.by("id")));
        }
    }

    record AdminQuery(@Min(0) @Max(1000000) Integer page, @Min(1) @Max(100) Integer size,
                      @Pattern(regexp = "PENDING|APPROVED|REJECTED") String status,
                      @Pattern(regexp = SUBMISSION_TYPES + "|LEGACY_UNCLASSIFIED") String documentType) {

        PageRequest pageable() {
            return new PageQuery(page, size).pageable();
        }
    }

    record RejectRequest(@NotBlank @Size(max = 500) String reason) {

        @JsonAnySetter
        void rejectUnknownField(String name, Object ignored) {
            throw new IllegalArgumentException("Unknown review field.");
        }
    }

    record PublicStatus(boolean verified) { }

    record OwnerView(UUID id, VerificationDocument.DocumentType documentType, VerificationDocument.Status status,
                     LocalDateTime submittedAt, LocalDateTime reviewedAt, String rejectionReason) {
    }

    record AdminView(UUID id, UUID userId, VerificationDocument.DocumentType documentType,
                     VerificationDocument.Status status, LocalDateTime submittedAt, LocalDateTime reviewedAt,
                     UUID reviewedBy, String rejectionReason, boolean downloadable) {
    }

    record PageView<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

        static <T> PageView<T> from(Page<T> page) {
            return new PageView<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
