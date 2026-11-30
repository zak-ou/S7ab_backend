package ma.s7hab.backend.searchalert;

import java.util.UUID;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "search_alert_deliveries")
class SearchAlertDelivery {
    @EmbeddedId
    private Key id;

    protected SearchAlertDelivery() { }

    SearchAlertDelivery(UUID alert, UUID listing) {
        id = new Key(alert, listing);
    }

    @Embeddable
    record Key(UUID alertId, UUID listingId) { }
}
