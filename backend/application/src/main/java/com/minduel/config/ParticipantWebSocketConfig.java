package com.minduel.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.api.ws.WebSocketGateway;
import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.BattleSnapshotResult;
import com.minduel.battle.application.GetBattleSnapshotQuery;
import com.minduel.battle.application.GetBattleSnapshotUseCase;
import com.minduel.battle.infrastructure.ws.ReplayBufferRepository;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.SubProtocolCapable;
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
    static ParticipantEventWebSocketHandler participantEventWebSocketHandler(
            RuntimeProperties.WebSocket properties,
            WebSocketGateway gateway,
            ReplayBufferRepository replay,
            GetBattleSnapshotUseCase snapshots,
            ObjectMapper mapper,
            Clock clock) {
        return new ParticipantEventWebSocketHandler(
                properties.maximumMessageBytes(), gateway, replay, snapshots, mapper, clock);
    }

    @Bean
    static RedisMessageListenerContainer participantEventListenerContainer(
            RedisConnectionFactory connectionFactory, ParticipantEventWebSocketHandler handler) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(handler, new PatternTopic("participant-events:*"));
        container.addMessageListener(handler, new ChannelTopic("websocket-session-revoked"));
        container.addMessageListener(handler, new ChannelTopic("websocket-account-revoked"));
        return container;
    }

    static final class ParticipantEventWebSocketHandler extends TextWebSocketHandler
            implements MessageListener, SubProtocolCapable {
        private static final String CHANNEL_PREFIX = "participant-events:";
        private static final String CONNECTION_ATTRIBUTE = "minduel.websocketConnectionId";
        private static final String DELIVERED_SEQUENCES_ATTRIBUTE = "minduel.websocketDeliveredSequences";
        private final Map<UUID, WebSocketSession> sessions = new ConcurrentHashMap<>();
        private final int maximumMessageBytes;
        private final WebSocketGateway gateway;
        private final ReplayBufferRepository replay;
        private final GetBattleSnapshotUseCase snapshots;
        private final ObjectMapper mapper;
        private final Clock clock;

        ParticipantEventWebSocketHandler(int maximumMessageBytes) {
            this(maximumMessageBytes, null, null, null, null, Clock.systemUTC());
        }

        ParticipantEventWebSocketHandler(int maximumMessageBytes, WebSocketGateway gateway) {
            this(maximumMessageBytes, gateway, null, null, null, Clock.systemUTC());
        }

        ParticipantEventWebSocketHandler(
                int maximumMessageBytes,
                WebSocketGateway gateway,
                ReplayBufferRepository replay,
                GetBattleSnapshotUseCase snapshots,
                ObjectMapper mapper,
                Clock clock) {
            this.maximumMessageBytes = maximumMessageBytes;
            this.gateway = gateway;
            this.replay = replay;
            this.snapshots = snapshots;
            this.mapper = mapper;
            this.clock = clock;
        }

        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            UUID accountId = requiredAccount(session);
            UUID connectionId = UUID.randomUUID();
            session.getAttributes().put(CONNECTION_ATTRIBUTE, connectionId);
            Map<UUID, Long> deliveredSequences = new ConcurrentHashMap<>();
            Object recoveryBattle =
                    session.getAttributes().get(CorrelationHandshakeInterceptor.RECOVERY_BATTLE_ATTRIBUTE);
            Object recoverySequence =
                    session.getAttributes().get(CorrelationHandshakeInterceptor.RECOVERY_SEQUENCE_ATTRIBUTE);
            if (recoveryBattle instanceof UUID battleId && recoverySequence instanceof Long sequence) {
                deliveredSequences.put(battleId, sequence);
            }
            session.getAttributes().put(DELIVERED_SEQUENCES_ATTRIBUTE, deliveredSequences);
            if (gateway != null) {
                String authorization = String.valueOf(
                        session.getAttributes().remove(CorrelationHandshakeInterceptor.AUTHORIZATION_ATTRIBUTE));
                String schema =
                        String.valueOf(session.getAttributes().get(CorrelationHandshakeInterceptor.SCHEMA_ATTRIBUTE));
                gateway.upgrade(new WebSocketGateway.UpgradeRequest(
                        connectionId, Map.of("Authorization", authorization), java.util.List.of(schema)));
            }
            WebSocketSession existing = sessions.putIfAbsent(accountId, session);
            if (existing != null && existing.isOpen()) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("participant session already connected"));
            } else if (existing != null) {
                sessions.replace(accountId, existing, session);
            }
            if (sessions.get(accountId) == session) sendRecovery(session, accountId);
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
            if (message.getPayloadLength() > maximumMessageBytes) {
                session.close(CloseStatus.TOO_BIG_TO_PROCESS);
                return;
            }
            if (gateway == null) return;
            UUID connectionId = requiredConnection(session);
            try {
                WebSocketGateway.DispatchResult result = gateway.onTextFrame(connectionId, message.getPayload());
                synchronized (session) {
                    session.sendMessage(
                            new TextMessage("{\"type\":\"COMMAND_RESULT\",\"outcome\":\"" + result.name() + "\"}"));
                }
            } catch (WebSocketGateway.ProtocolViolation violation) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("protocol violation"));
            }
        }

        @Override
        protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
            ByteBuffer payload = message.getPayload().duplicate();
            byte[] body = new byte[payload.remaining()];
            payload.get(body);
            if (gateway != null) gateway.onBinaryFrame(requiredConnection(session), body);
            closeQuietly(session, CloseStatus.POLICY_VIOLATION.withReason("binary commands prohibited"));
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            Object accountId = session.getAttributes().get(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE);
            if (accountId instanceof UUID id) {
                sessions.remove(id, session);
            }
            if (gateway != null) gateway.close(connectionId(session));
        }

        @Override
        public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
            session.close(CloseStatus.SERVER_ERROR);
        }

        @Override
        public void onMessage(Message message, byte[] pattern) {
            String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
            if (channel.equals("websocket-session-revoked")) {
                closeRevoked(message, AccessTokenAuthenticationFilter.SESSION_ATTRIBUTE);
                return;
            }
            if (channel.equals("websocket-account-revoked")) {
                closeRevoked(message, AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE);
                return;
            }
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
                EventCursor cursor = eventCursor(body);
                if (cursor != null
                        && cursor.sequence() <= deliveredSequences(session).getOrDefault(cursor.battleId(), -1L))
                    return;
                if (gateway != null && cursor != null) {
                    gateway.reserveOutbound(requiredConnection(session));
                }
                synchronized (session) {
                    session.sendMessage(new TextMessage(body));
                }
                if (cursor != null) deliveredSequences(session).put(cursor.battleId(), cursor.sequence());
            } catch (IOException | WebSocketGateway.BackpressureExceeded deliveryFailure) {
                sessions.remove(accountId, session);
                closeQuietly(session, CloseStatus.SERVER_ERROR);
            }
        }

        private void sendRecovery(WebSocketSession session, UUID accountId) throws IOException {
            Object battleValue = session.getAttributes().get(CorrelationHandshakeInterceptor.RECOVERY_BATTLE_ATTRIBUTE);
            Object sequenceValue =
                    session.getAttributes().get(CorrelationHandshakeInterceptor.RECOVERY_SEQUENCE_ATTRIBUTE);
            if (!(battleValue instanceof UUID battleId)
                    || !(sequenceValue instanceof Long afterSequence)
                    || replay == null
                    || snapshots == null
                    || mapper == null) return;
            ReplayBufferRepository.ReplayResult result = replay.replayAfter(battleId, accountId, afterSequence, "1.0");
            if (result.mode() == ReplayBufferRepository.Mode.REPLAY) {
                for (ReplayBufferRepository.StoredEvent event : result.events()) {
                    synchronized (session) {
                        session.sendMessage(new TextMessage(event.json()));
                    }
                    deliveredSequences(session).put(battleId, event.sequence());
                }
                return;
            }
            UUID correlationId = correlationId(session);
            BattleSnapshotResult snapshot = snapshots.get(
                    new GetBattleSnapshotQuery(battleId, null),
                    new ActorContext(correlationId, Optional.of(accountId), "websocket-recovery"));
            String json = mapper.writeValueAsString(snapshotEnvelope(snapshot, correlationId));
            synchronized (session) {
                session.sendMessage(new TextMessage(json));
            }
            deliveredSequences(session).put(snapshot.battleId(), snapshot.sequence());
        }

        private Map<String, Object> snapshotEnvelope(BattleSnapshotResult snapshot, UUID correlationId) {
            Map<String, Object> participant = Map.of(
                    "participantId", snapshot.participant().participantId(),
                    "ready", snapshot.participant().ready(),
                    "connected", snapshot.participant().connected(),
                    "submittedCurrentAction", snapshot.participant().submittedCurrentAction());
            Map<String, Object> opponent = Map.of(
                    "participantId", snapshot.opponent().participantId(),
                    "alias", snapshot.opponent().alias(),
                    "avatarId", snapshot.opponent().avatarId(),
                    "ready", snapshot.opponent().ready(),
                    "connected", snapshot.opponent().connected());
            Map<String, Object> deadlines = new LinkedHashMap<>();
            deadlines.put("currentDeadline", snapshot.deadline());
            deadlines.put("warningAt", null);
            deadlines.put("softDeadline", null);
            deadlines.put("maximumDeadline", null);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put(
                    "battle",
                    Map.of("battleId", snapshot.battleId(), "participant", participant, "opponent", opponent));
            payload.put("currentSequence", snapshot.sequence());
            payload.put("state", snapshot.state().name());
            payload.put("round", null);
            payload.put("deadlines", deadlines);
            payload.put("participantScores", Map.of("revealState", "NOT_SUBMITTED"));
            return Map.of(
                    "schemaVersion",
                    "1.0",
                    "eventId",
                    UUID.randomUUID(),
                    "type",
                    "STATE_SNAPSHOT",
                    "battleId",
                    snapshot.battleId(),
                    "sequence",
                    snapshot.sequence(),
                    "serverTime",
                    clock.instant(),
                    "correlationId",
                    correlationId,
                    "payload",
                    payload);
        }

        private void closeRevoked(Message message, String attributeName) {
            UUID revoked;
            try {
                revoked = UUID.fromString(new String(message.getBody(), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException invalid) {
                return;
            }
            sessions.entrySet().removeIf(entry -> {
                WebSocketSession session = entry.getValue();
                if (!revoked.equals(session.getAttributes().get(attributeName))) return false;
                if (gateway != null) gateway.close(connectionId(session));
                closeQuietly(session, CloseStatus.POLICY_VIOLATION.withReason("session revoked"));
                return true;
            });
        }

        private EventCursor eventCursor(byte[] body) {
            if (mapper == null) return null;
            try {
                JsonNode envelope = mapper.readTree(body);
                JsonNode sequence = envelope.get("sequence");
                JsonNode battleId = envelope.get("battleId");
                return sequence != null && sequence.canConvertToLong() && battleId != null && battleId.isTextual()
                        ? new EventCursor(UUID.fromString(battleId.textValue()), sequence.longValue())
                        : null;
            } catch (IOException | IllegalArgumentException invalidEvent) {
                return null;
            }
        }

        @SuppressWarnings("unchecked")
        private static Map<UUID, Long> deliveredSequences(WebSocketSession session) {
            Object value = session.getAttributes().get(DELIVERED_SEQUENCES_ATTRIBUTE);
            return value instanceof Map<?, ?> map ? (Map<UUID, Long>) map : Map.of();
        }

        private record EventCursor(UUID battleId, long sequence) {}

        private static UUID correlationId(WebSocketSession session) {
            try {
                return UUID.fromString(
                        String.valueOf(session.getAttributes().get(CorrelationHandshakeInterceptor.ATTRIBUTE)));
            } catch (IllegalArgumentException invalid) {
                return UUID.randomUUID();
            }
        }

        private static UUID requiredAccount(WebSocketSession session) {
            Object accountId = session.getAttributes().get(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE);
            if (accountId instanceof UUID id) {
                return id;
            }
            throw new IllegalStateException("authenticated account missing from WebSocket session");
        }

        private static UUID requiredConnection(WebSocketSession session) {
            UUID id = connectionId(session);
            if (id == null) throw new IllegalStateException("WebSocket connection identifier missing");
            return id;
        }

        private static UUID connectionId(WebSocketSession session) {
            Object value = session.getAttributes().get(CONNECTION_ATTRIBUTE);
            return value instanceof UUID id ? id : null;
        }

        @Override
        public java.util.List<String> getSubProtocols() {
            return java.util.List.of(CorrelationHandshakeInterceptor.SUBPROTOCOL);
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
