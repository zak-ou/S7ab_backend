package ma.s7hab.backend.searchalert;

import java.util.UUID;

import ma.s7hab.backend.listing.ListingPublishedEvent;
import ma.s7hab.backend.notifications.NotificationBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class ListingPublishedListener {
    private static final Logger log = LoggerFactory.getLogger(ListingPublishedListener.class);
    private final SearchAlertDispatch dispatch;
    private final NotificationBroadcaster broadcaster;

    ListingPublishedListener(SearchAlertDispatch dispatch, NotificationBroadcaster broadcaster) {
        this.dispatch = dispatch;
        this.broadcaster = broadcaster;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void published(ListingPublishedEvent event) {
        UUID cursor = new UUID(0, 0);
        try {
            while (cursor != null) {
                var batch = dispatch.dispatch(event.listingId(), cursor);
                for (var signal : batch.signals()) broadcaster.send(signal.recipient(), signal.notification());
                cursor = batch.next();
            }
        } catch (RuntimeException failure) {
            log.error("Failed to process search alerts for published listing {}", event.listingId(), failure);
        }
    }
}
