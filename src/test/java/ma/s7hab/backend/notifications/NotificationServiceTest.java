package ma.s7hab.backend.notifications;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificationServiceTest {
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2027-01-03T10:15:30Z"), ZoneOffset.UTC);
    private final NotificationPreferenceRepository preferences = mock(NotificationPreferenceRepository.class);
    private final NotificationService service = new NotificationService(repository, users, clock, preferences);
    private final UUID recipient = UUID.randomUUID();

    @Test
    void savesAnUnreadNotificationForAnActiveRecipient() {
        var user = mock(User.class);
        when(user.getStatus()).thenReturn(User.Status.ACTIVE);
        when(users.findById(recipient)).thenReturn(Optional.of(user));

        when(repository.save(org.mockito.ArgumentMatchers.any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        service.create(event("/messages"));

        var saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        var value = saved.getValue().view();
        assertEquals(NotificationType.MESSAGE_RECEIVED, value.type());
        assertEquals("/messages", value.targetUrl());
        assertEquals(LocalDateTime.now(clock), value.createdAt());
        assertFalse(value.read());
    }

    @Test
    void rejectsExternalTargetsBeforeLoadingAnyUser() {
        for (String path : new String[]{"https://example.test", "//example.test", "/../messages"}) {
            assertThrows(IllegalArgumentException.class, () -> service.create(event(path)));
        }
        verifyNoInteractions(users, repository);
    }

    @Test
    void accountSecurityRemainsEnabledEvenWhenEveryCategoryIsDisabled() {
        var user = mock(User.class);
        when(user.getStatus()).thenReturn(User.Status.ACTIVE);
        when(users.findById(recipient)).thenReturn(Optional.of(user));
        var preference = new NotificationPreference(user);
        preference.update(new NotificationPreferenceValues(false, false, false, false, false, false, false));
        when(preferences.findById(recipient)).thenReturn(Optional.of(preference));
        for (NotificationType type : NotificationType.values()) {
            if (type != NotificationType.ACCOUNT_SECURITY) {
                org.junit.jupiter.api.Assertions.assertNull(service.create(
                        new NotificationRequested(recipient, type, "Titre", "Message", "/settings")));
            }
        }
        verifyNoInteractions(repository);
        when(repository.save(org.mockito.ArgumentMatchers.any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertEquals(NotificationType.ACCOUNT_SECURITY, service.create(
                new NotificationRequested(recipient, NotificationType.ACCOUNT_SECURITY, "Alerte", "Message", "/settings")).type());
    }

    private NotificationRequested event(String path) {
        return new NotificationRequested(recipient, NotificationType.MESSAGE_RECEIVED, "Message", "Message reçu", path);
    }
}
