package ma.s7hab.backend.notifications;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import java.util.regex.Pattern;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class NotificationService {
    private static final Pattern INTERNAL_PATH = Pattern.compile("/[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*");
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final NotificationPreferenceRepository preferences;
    private final Clock clock;
    @PersistenceContext
    private EntityManager entities;

    NotificationService(NotificationRepository notifications, UserRepository users, Clock clock, NotificationPreferenceRepository preferences) {
        this.notifications = notifications;
        this.users = users;
        this.clock = clock;
        this.preferences = preferences;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationDtos.Item create(NotificationRequested event) {
        validate(event);
        return users.findById(event.recipientId()).filter(user -> user.getStatus() == User.Status.ACTIVE)
                .filter(user -> event.type() == NotificationType.ACCOUNT_SECURITY ||
                        preferences.findById(event.recipientId()).map(value -> value.view().allows(event.type())).orElse(true))
                .map(user -> notifications.save(new Notification(user, event, LocalDateTime.now(clock))).view())
                .orElse(null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Map<UUID, UUID> createBatch(Map<UUID, NotificationRequested> requests) {
        var recipients = requests.values().stream().map(NotificationRequested::recipientId).collect(Collectors.toSet());
        var accounts = new HashMap<UUID, User>();
        users.findAllById(recipients).forEach(user -> accounts.put(user.getId(), user));
        var settings = preferences.findAllById(recipients).stream()
                .collect(Collectors.toMap(NotificationPreference::userId, NotificationPreference::view));
        var created = new LinkedHashMap<UUID, UUID>();
        for (var request : requests.entrySet()) {
            var event = request.getValue();
            validate(event);
            var user = accounts.get(event.recipientId());
            var preference = settings.get(event.recipientId());
            if (user == null || user.getStatus() != User.Status.ACTIVE ||
                    (preference != null && !preference.allows(event.type()))) continue;
            var item = new Notification(user, event, LocalDateTime.now(clock));
            entities.persist(item);
            created.put(request.getKey(), item.view().id());
        }
        return created;
    }

    private static void validate(NotificationRequested event) {
        Objects.requireNonNull(event.recipientId());
        Objects.requireNonNull(event.type());
        if (!validText(event.title(), 160) || !validText(event.message(), 500)
                || !validText(event.targetUrl(), 300) || !INTERNAL_PATH.matcher(event.targetUrl()).matches()) {
            throw new IllegalArgumentException("Invalid notification content or target path.");
        }
    }

    private static boolean validText(String text, int limit) {
        return text != null && !text.isBlank() && text.length() <= limit;
    }

    public NotificationDtos.PageView list(Jwt principal, int page, int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination.");
        }
        var result = notifications.findByRecipient_Id(recipient(principal), PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))));
        return new NotificationDtos.PageView(result.map(Notification::view).getContent(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    public NotificationDtos.UnreadCount unread(Jwt principal) {
        return new NotificationDtos.UnreadCount(notifications.countByRecipient_IdAndReadFalse(recipient(principal)));
    }

    @Transactional
    public NotificationDtos.Item read(Jwt principal, UUID id) {
        var item = owned(id, recipient(principal));
        item.markRead();
        return item.view();
    }

    @Transactional
    public void readAll(Jwt principal) {
        notifications.markAllRead(recipient(principal));
    }

    @Transactional
    public void delete(Jwt principal, UUID id) {
        notifications.delete(owned(id, recipient(principal)));
    }

    @Transactional
    public void deleteAll(Jwt principal) {
        notifications.deleteAllFor(recipient(principal));
    }

    private Notification owned(UUID id, UUID recipient) {
        return notifications.findByIdAndRecipient_Id(id, recipient).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found."));
    }

    private UUID recipient(Jwt principal) {
        if (principal != null) {
            UUID id = UUID.fromString(principal.getSubject());
            if (users.existsByIdAndStatus(id, User.Status.ACTIVE)) return id;
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
    }
}
