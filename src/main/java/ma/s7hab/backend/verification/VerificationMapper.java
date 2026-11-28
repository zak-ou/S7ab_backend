package ma.s7hab.backend.verification;

final class VerificationMapper {

    private VerificationMapper() {
    }

    static VerificationDtos.OwnerView owner(VerificationDocument document) {
        return new VerificationDtos.OwnerView(document.getId(), document.getDocumentType(), document.getStatus(),
                document.getSubmittedAt(), document.getReviewedAt(), document.rejectionReason());
    }

    static VerificationDtos.AdminView admin(VerificationDocument document) {
        return new VerificationDtos.AdminView(document.getId(), document.getUser().getId(), document.getDocumentType(),
                document.getStatus(), document.getSubmittedAt(), document.getReviewedAt(),
                document.reviewer() == null ? null : document.reviewer().getId(),
                document.rejectionReason(), document.contentType() != null);
    }
}
