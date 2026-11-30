package ma.s7hab.backend.searchalert;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import ma.s7hab.backend.listing.PublishedListingAccess;
import ma.s7hab.backend.notifications.NotificationRequested;
import ma.s7hab.backend.notifications.NotificationService;
import ma.s7hab.backend.notifications.NotificationType;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class SearchAlertDispatch {
    private final PublishedListingAccess listings;
    private final SearchAlertRepository alerts;
    private final NotificationService notifications;
    private final EntityManager entities;

    SearchAlertDispatch(PublishedListingAccess listings, SearchAlertRepository alerts,
                        NotificationService notifications, EntityManager entities) {
        this.listings = listings;
        this.alerts = alerts;
        this.notifications = notifications;
        this.entities = entities;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Batch dispatch(UUID listingId, UUID cursor) {
        var listing = listings.lockActive(listingId).orElse(null);
        if (listing == null) return new Batch(null, List.of());

        var matches = alerts.match(cursor, listing.ownerId(), listing.city(), listing.type(), listing.budget(),
                listing.availableFrom(), listingId, PageRequest.ofSize(100));
        if (matches.isEmpty()) return new Batch(null, List.of());

        var requests = new LinkedHashMap<UUID, NotificationRequested>();
        for (var alert : matches) {
            requests.put(alert.id(), new NotificationRequested(alert.recipientId(), NotificationType.SEARCH_ALERT_MATCH,
                    "Une annonce correspond à votre alerte",
                    "Une nouvelle annonce correspond à votre recherche enregistrée.", "/listings/" + listingId));
        }
        var created = notifications.createBatch(requests);
        // The listing lock serializes dispatches. The primary key protects the invariant in the database.
        created.keySet().forEach(alertId -> entities.persist(new SearchAlertDelivery(alertId, listingId)));
        var signals = created.entrySet().stream()
                .map(row -> new Signal(requests.get(row.getKey()).recipientId(), row.getValue())).toList();
        return new Batch(matches.size() < 100 ? null : matches.getLast().id(), signals);
    }

    record Batch(UUID next, List<Signal> signals) { }
    record Signal(UUID recipient, UUID notification) { }
}
