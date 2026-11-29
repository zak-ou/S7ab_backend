package ma.s7hab.backend.notifications;

import java.util.UUID;

import ma.s7hab.backend.expense.ExpenseCreatedEvent;
import ma.s7hab.backend.expense.ExpenseSettlementEvent;
import ma.s7hab.backend.listing.ListingFavoritedEvent;
import ma.s7hab.backend.messaging.MessageSentEvent;
import ma.s7hab.backend.review.ReviewApprovedEvent;
import ma.s7hab.backend.verification.VerificationApprovedEvent;
import ma.s7hab.backend.verification.VerificationRejectedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);
    private final NotificationService service;

    private final SimpMessagingTemplate messaging;

    NotificationListener(NotificationService service, SimpMessagingTemplate messaging) {
        this.service = service;
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void messageSent(MessageSentEvent event) {
        notify(event.recipientId(), NotificationType.MESSAGE_RECEIVED,
                "Nouveau message", "Vous avez reçu un message privé.", "/messages/" + event.conversationId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void verificationApproved(VerificationApprovedEvent event) {
        notify(event.ownerId(), NotificationType.VERIFICATION_APPROVED, "Vérification approuvée",
                "Votre justificatif a été approuvé.", "/profile/verification");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void verificationRejected(VerificationRejectedEvent event) {
        notify(event.ownerId(), NotificationType.VERIFICATION_REJECTED, "Vérification refusée",
                "Consultez le motif du refus dans votre espace de vérification.", "/profile/verification");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void reviewApproved(ReviewApprovedEvent event) {
        notify(event.reviewedUserId(), NotificationType.NEW_REVIEW,
                "Nouvel avis", "Un avis de colocation a été publié sur votre profil.", "/users/" + event.reviewedUserId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void expenseCreated(ExpenseCreatedEvent event) {
        for (UUID recipient : event.recipientIds()) {
            notify(recipient, NotificationType.NEW_EXPENSE, "Nouvelle dépense",
                    "Une dépense partagée vous concerne.", "/expenses/" + event.householdId());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void expenseSettled(ExpenseSettlementEvent event) {
        notify(event.receiverId(), NotificationType.EXPENSE_SETTLEMENT, "Remboursement enregistré",
                "Un remboursement a été enregistré dans votre foyer.", "/expenses/" + event.householdId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void listingFavorited(ListingFavoritedEvent event) {
        notify(event.ownerId(), NotificationType.LISTING_FAVORITED, "Annonce ajoutée aux favoris",
                "Votre annonce a été ajoutée aux favoris.", "/listings/" + event.listingId());
    }

    private void notify(UUID recipient, NotificationType type, String title, String message, String target) {
        try {
            var item = service.create(new NotificationRequested(recipient, type, title, message, target));
            if (item != null) messaging.convertAndSendToUser(recipient.toString(), "/queue/notifications", item.id().toString());
        } catch (RuntimeException failure) {
            log.error("Failed to record or deliver notification of type {}", type, failure);
        }
    }
}
