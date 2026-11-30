package ma.s7hab.backend.searchalert;

import java.util.UUID;

import ma.s7hab.backend.listing.ListingPublishedEvent;
import ma.s7hab.backend.notifications.NotificationBroadcaster;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListingPublishedListenerTest {
    @Test
    void notificationWriteFailureDoesNotEscapeAnAlreadyCommittedPublication() {
        var dispatch = mock(SearchAlertDispatch.class);
        var broadcaster = mock(NotificationBroadcaster.class);
        var listing = UUID.randomUUID();
        when(dispatch.dispatch(listing, new UUID(0, 0))).thenThrow(new IllegalStateException("Test storage outage"));

        assertDoesNotThrow(() -> new ListingPublishedListener(dispatch, broadcaster)
                .published(new ListingPublishedEvent(listing)));

        verifyNoInteractions(broadcaster);
    }
}
