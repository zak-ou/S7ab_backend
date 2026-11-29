package ma.s7hab.backend.notifications;

import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import ma.s7hab.backend.user.User;
import ma.s7hab.backend.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
class NotificationSocketConfig implements WebSocketMessageBrokerConfigurer {
    private static final String PERSONAL = "/user/queue/notifications";
    private static final int MAX_SESSIONS_PER_ACCOUNT = 5;
    private static final int MAX_SESSIONS = 1000;

    private final JwtDecoder decoder;
    private final UserRepository users;
    private final Clock clock;
    private final String[] origins;
    private final Map<String, WebSocketSession> sockets = new ConcurrentHashMap<>();
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    NotificationSocketConfig(JwtDecoder decoder, UserRepository users, Clock clock,
            @Value("${NOTIFICATION_SOCKET_ORIGINS:${app.cors.allowed-origins}}") String origins) {
        this.decoder = decoder;
        this.users = users;
        this.clock = clock;
        this.origins = Arrays.stream(origins.split(",")).map(String::trim).filter(value -> !value.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/notifications").setAllowedOrigins(origins);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setTimeToFirstMessage(5000).setMessageSizeLimit(8192)
                .setSendBufferSizeLimit(32768).setSendTimeLimit(5000);
        registration.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession socket) throws Exception {
                sockets.put(socket.getId(), socket);
                super.afterConnectionEstablished(socket);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) throws Exception {
                sockets.remove(socket.getId());
                sessions.remove(socket.getId());
                super.afterConnectionClosed(socket, status);
            }
        });
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                var frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (frame == null || frame.getSessionId() == null) throw denied();
                var command = frame.getCommand();
                if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
                    connect(frame);
                } else if (command != StompCommand.DISCONNECT) {
                    var session = sessions.get(frame.getSessionId());
                    if (session == null || !clock.instant().isBefore(session.expires())) throw denied();
                    if (command == StompCommand.SUBSCRIBE) {
                        if (!PERSONAL.equals(frame.getDestination()) || frame.getSubscriptionId() == null || !session.subscribe(frame.getSubscriptionId())) {
                            throw denied();
                        }
                    } else if (command == StompCommand.UNSUBSCRIBE) {
                        session.unsubscribe(frame.getSubscriptionId());
                    } else if (command != null) {
                        throw denied();
                    }
                }
                return message;
            }
        });
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) == SimpMessageType.MESSAGE) {
                    var id = SimpMessageHeaderAccessor.getSessionId(message.getHeaders());
                    var session = id == null ? null : sessions.get(id);
                    if (session == null || !clock.instant().isBefore(session.expires())) return null;
                }
                return message;
            }
        });
    }

    private void connect(StompHeaderAccessor frame) {
        String token = frame.getFirstNativeHeader("Authorization");
        frame.removeNativeHeader("Authorization");
        if (token == null || !token.startsWith("Bearer ")) throw denied();
        try {
            var jwt = decoder.decode(token.substring(7));
            if (!NotificationSocketTicket.PURPOSE.equals(jwt.getClaimAsString(NotificationSocketTicket.PURPOSE_CLAIM))
                    || !users.existsByIdAndStatus(UUID.fromString(jwt.getSubject()), User.Status.ACTIVE)) throw denied();
            var session = new Session(jwt.getSubject(), jwt.getExpiresAt());
            synchronized (sessions) {
                if (sessions.size() >= MAX_SESSIONS || sessions.containsKey(frame.getSessionId())
                        || sessions.values().stream().filter(item -> item.user().equals(session.user())).count() >= MAX_SESSIONS_PER_ACCOUNT) {
                    throw denied();
                }
                sessions.put(frame.getSessionId(), session);
            }
            frame.setUser(new JwtAuthenticationToken(jwt));
            String sessionId = frame.getSessionId();
            long remaining = Math.max(1, Duration.between(clock.instant(), session.expires()).toMillis() + 1);
            CompletableFuture.delayedExecutor(remaining, TimeUnit.MILLISECONDS)
                    .execute(() -> closeExpired(sessionId, session));

        } catch (JwtException error) {
            throw denied();
        }
    }

    private void closeExpired(String id, Session session) {
        if (!sessions.remove(id, session)) return;
        var socket = sockets.get(id);
        if (socket != null && socket.isOpen()) {
            try {
                socket.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException ignored) {
                // The transport may already have closed.
            }
        }
    }

    @EventListener
    public void disconnected(SessionDisconnectEvent event) {
        sessions.remove(event.getSessionId());
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("WebSocket access denied.");
    }

    private static final class Session {
        private final String user;
        private final Instant expires;
        private String subscription;

        Session(String user, Instant expires) { this.user = user; this.expires = expires; }
        String user() { return user; }
        Instant expires() { return expires; }

        synchronized boolean subscribe(String id) {
            if (subscription != null) return false;
            subscription = id;
            return true;
        }

        synchronized void unsubscribe(String id) {
            if (id != null && id.equals(subscription)) subscription = null;
        }
    }
}
