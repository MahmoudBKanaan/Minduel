package com.minduel.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** Authenticated participant event delivery over the configured raw WebSocket endpoint. */
@Configuration(proxyBeanMethods = false)
@EnableWebSocket
class ParticipantWebSocketConfig implements WebSocketConfigurer {
    private final RuntimeProperties.WebSocket properties;
    private final CorrelationHandshakeInterceptor handshake;
    private final ParticipantEventWebSocketHandler handler;

    ParticipantWebSocketConfig(
            RuntimeProperties.WebSocket properties,
            CorrelationHandshakeInterceptor handshake,
            ParticipantEventWebSocketHandler handler) {
        this.properties = properties;
        this.handshake = handshake;
        this.handler = handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, properties.endpoint())
                .addInterceptors(handshake)
                .setAllowedOrigins();
    }

    @Bean
    static ParticipantEventWebSocketHandler participantEventWebSocketHandler(RuntimeProperties.WebSocket properties) {
        return new ParticipantEventWebSocketHandler(properties.maximumMessageBytes());
    }

    @Bean
    static RedisMessageListenerContainer participantEventListenerContainer(
            RedisConnectionFactory connectionFactory, ParticipantEventWebSocketHandler handler) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(handler, new PatternTopic("participant-events:*"));
        return container;
    }

    static final class ParticipantEventWebSocketHandler extends TextWebSocketHandler implements MessageListener {
        private static final String CHANNEL_PREFIX = "participant-events:";
        private final Map<UUID, WebSocketSession> sessions = new ConcurrentHashMap<>();
        private final int maximumMessageBytes;

        ParticipantEventWebSocketHandler(int maximumMessageBytes) {
            this.maximumMessageBytes = maximumMessageBytes;
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            UUID accountId = requiredAccount(session);
            WebSocketSession existing = sessions.putIfAbsent(accountId, session);
            if (existing != null && existing.isOpen()) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("participant session already connected"));
            } else if (existing != null) {
                sessions.replace(accountId, existing, session);
            }
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
            if (message.getPayloadLength() > maximumMessageBytes) {
                session.close(CloseStatus.TOO_BIG_TO_PROCESS);
            }
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            Object accountId = session.getAttributes().get(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE);
            if (accountId instanceof UUID id) {
                sessions.remove(id, session);
            }
        }

        @Override
        public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
            session.close(CloseStatus.SERVER_ERROR);
        }

        @Override
        public void onMessage(Message message, byte[] pattern) {
            String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
            if (!channel.startsWith(CHANNEL_PREFIX)) {
                return;
            }
            UUID accountId;
            try {
                accountId = UUID.fromString(channel.substring(CHANNEL_PREFIX.length()));
            } catch (IllegalArgumentException invalidChannel) {
                return;
            }
            WebSocketSession session = sessions.get(accountId);
            if (session == null || !session.isOpen()) {
                return;
            }
            byte[] body = message.getBody();
            if (body.length > maximumMessageBytes) {
                closeQuietly(session, CloseStatus.TOO_BIG_TO_PROCESS);
                return;
            }
            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(body));
                }
            } catch (IOException deliveryFailure) {
                sessions.remove(accountId, session);
                closeQuietly(session, CloseStatus.SERVER_ERROR);
            }
        }

        private static UUID requiredAccount(WebSocketSession session) {
            Object accountId = session.getAttributes().get(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE);
            if (accountId instanceof UUID id) {
                return id;
            }
            throw new IllegalStateException("authenticated account missing from WebSocket session");
        }

        private static void closeQuietly(WebSocketSession session, CloseStatus status) {
            try {
                session.close(status);
            } catch (IOException ignored) {
                // The connection is already unusable; removal from the registry is sufficient.
            }
        }
    }
}
