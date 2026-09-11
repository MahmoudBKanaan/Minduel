package com.minduel.battle.api.ws;

import com.minduel.battle.api.ws.command.WebSocketCommandObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Authenticated, version-negotiated boundary for one participant session per connection. */
public final class WebSocketGateway {
    public static final int MAX_IN_FLIGHT_EVENTS = 128;
    public static final int MAX_CONNECTIONS_PER_ACCOUNT = 2;
    public static final int MAX_CONNECTIONS_PER_INSTANCE = 100_000;
    public static final int BURST_COMMAND_LIMIT = 20;
    public static final int SUSTAINED_COMMAND_LIMIT = 120;
    public static final Duration IDLE_TIMEOUT = Duration.ofSeconds(90);
    private final BearerTokenAuthenticator authenticator;
    private final SchemaVersionNegotiator versions;
    private final ParticipantSessionRegistry sessions;
    private final StrictCommandDispatcher commands;
    private final WebSocketCommandObjectMapper commandMapper;
    private final JsonMapper envelopeMapper = JsonMapper.builder().build();
    private final Map<UUID, ConnectionState> connections = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> accountConnections = new ConcurrentHashMap<>();
    private final Clock clock;

    public WebSocketGateway(
            BearerTokenAuthenticator authenticator,
            SchemaVersionNegotiator versions,
            ParticipantSessionRegistry sessions,
            StrictCommandDispatcher commands,
            WebSocketCommandObjectMapper commandMapper) {
        this(authenticator, versions, sessions, commands, commandMapper, Clock.systemUTC());
    }

    WebSocketGateway(
            BearerTokenAuthenticator authenticator,
            SchemaVersionNegotiator versions,
            ParticipantSessionRegistry sessions,
            StrictCommandDispatcher commands,
            WebSocketCommandObjectMapper commandMapper,
            Clock clock) {
        this.authenticator = require(authenticator);
        this.versions = require(versions);
        this.sessions = require(sessions);
        this.commands = require(commands);
        this.commandMapper = require(commandMapper);
        this.clock = require(clock);
    }

    public UpgradeResult upgrade(UpgradeRequest request) {
        if (request == null || request.connectionId() == null) throw new UpgradeRejected(400, "Invalid upgrade");
        String authorization = request.headers().get("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer "))
            throw new UpgradeRejected(401, "Bearer authentication required");
        AuthenticatedParticipant participant = authenticator.authenticate(authorization.substring(7));
        if (connections.size() >= MAX_CONNECTIONS_PER_INSTANCE) {
            throw new UpgradeRejected(503, "Connection capacity reached");
        }
        AtomicInteger accountCount =
                accountConnections.computeIfAbsent(participant.accountId(), ignored -> new AtomicInteger());
        if (accountCount.incrementAndGet() > MAX_CONNECTIONS_PER_ACCOUNT) {
            decrementAccount(participant.accountId());
            throw new UpgradeRejected(429, "Connection limit reached");
        }
        try {
            String schemaVersion = versions.negotiate(request.offeredSchemaVersions());
            ParticipantSession binding = sessions.bindExactlyOne(
                    request.connectionId(),
                    participant.accountId(),
                    participant.participantId(),
                    participant.sessionId());
            ConnectionState previous = connections.putIfAbsent(
                    request.connectionId(), new ConnectionState(binding, schemaVersion, clock.instant()));
            if (previous != null) {
                sessions.unbind(binding);
                throw new UpgradeRejected(409, "Connection already bound");
            }
            return new UpgradeResult(schemaVersion, binding);
        } catch (RuntimeException exception) {
            decrementAccount(participant.accountId());
            throw exception;
        }
    }

    public DispatchResult onTextFrame(UUID connectionId, String frame) throws Exception {
        ConnectionState state = requireConnection(connectionId);
        if (!state.acceptCommand(clock.instant())) {
            disconnectForProtocolViolation(connectionId, "Command rate exceeded");
        }
        if (frame == null
                || frame.getBytes(StandardCharsets.UTF_8).length > WebSocketCommandObjectMapper.MAX_TEXT_FRAME_BYTES) {
            disconnectForProtocolViolation(connectionId, "Text command exceeds 16 KiB");
        }
        JsonNode envelope = envelopeMapper.readTree(frame);
        String schemaVersion = requiredText(envelope, "schemaVersion");
        if (!state.schemaVersion().equals(schemaVersion)) throw new ProtocolViolation("Schema version changed");
        String type = requiredText(envelope, "type");
        Object command =
                switch (type) {
                    case "MATCH_ACCEPT" -> commandMapper.readMatchAcceptTextFrame(frame);
                    case "COMPETITION_VOTE" -> commandMapper.readCompetitionVoteTextFrame(frame);
                    case "ANSWER_STARTED" -> commandMapper.readAnswerStartedTextFrame(frame);
                    case "ANSWER_COMPLETED" -> commandMapper.readAnswerCompletedTextFrame(frame);
                    case "SUBMIT_PEER_SCORE" -> commandMapper.readSubmitPeerScoreTextFrame(frame);
                    case "SUBMIT_FAIRNESS_RESPONSE" -> commandMapper.readSubmitFairnessResponseTextFrame(frame);
                    case "DISCUSSION_READY" -> commandMapper.readDiscussionReadyTextFrame(frame);
                    case "NEXT_ROUND_READY" -> commandMapper.readNextRoundReadyTextFrame(frame);
                    case "LEAVE_BATTLE" -> commandMapper.readLeaveBattleTextFrame(frame);
                    case "HEARTBEAT" -> commandMapper.readHeartbeatTextFrame(frame);
                    case "ACK" -> commandMapper.readAckTextFrame(frame);
                    default -> throw new ProtocolViolation("Unknown command type");
                };
        DispatchResult result = commands.dispatch(command, state.binding());
        sessions.touch(state.binding());
        if (result == DispatchResult.ACKNOWLEDGED
                && command instanceof com.minduel.battle.api.ws.command.AckCommand acknowledgement) {
            acknowledgeOutbound(connectionId, acknowledgement.payload().acknowledgedSequence());
        }
        return result;
    }

    public void onBinaryFrame(UUID connectionId, byte[] frame) {
        requireConnection(connectionId);
        disconnectForProtocolViolation(connectionId, "Binary WebSocket commands are prohibited");
    }

    public void reserveOutbound(UUID connectionId) {
        ConnectionState state = requireConnection(connectionId);
        if (!state.reserve()) {
            close(connectionId);
            throw new BackpressureExceeded("Too many unacknowledged events");
        }
    }

    public void acknowledgeOutbound(UUID connectionId, long sequence) {
        requireConnection(connectionId).acknowledge(sequence, clock.instant());
    }

    public void close(UUID connectionId) {
        ConnectionState removed = connections.remove(connectionId);
        if (removed != null) {
            sessions.unbind(removed.binding());
            decrementAccount(removed.binding().accountId());
        }
    }

    public int closeIdleConnections() {
        Instant cutoff = clock.instant().minus(IDLE_TIMEOUT);
        List<UUID> idle = connections.entrySet().stream()
                .filter(entry -> !entry.getValue().lastActivity().isAfter(cutoff))
                .map(Map.Entry::getKey)
                .toList();
        idle.forEach(this::close);
        return idle.size();
    }

    int retainedConnectionCount() {
        return connections.size();
    }

    private void decrementAccount(UUID accountId) {
        accountConnections.computeIfPresent(accountId, (ignored, count) -> count.decrementAndGet() <= 0 ? null : count);
    }

    private void disconnectForProtocolViolation(UUID connectionId, String message) {
        close(connectionId);
        throw new ProtocolViolation(message);
    }

    private ConnectionState requireConnection(UUID id) {
        ConnectionState state = id == null ? null : connections.get(id);
        if (state == null) throw new ProtocolViolation("Connection is not authenticated and bound");
        return state;
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.isTextual()) throw new ProtocolViolation("Missing " + field);
        return value.asText();
    }

    private static <T> T require(T value) {
        return java.util.Objects.requireNonNull(value);
    }

    static final class ConnectionState {
        private final ParticipantSession binding;
        private final String schemaVersion;
        private long lastAcknowledged = -1;
        private int inFlight;
        private Instant lastActivity;
        private Instant burstStarted;
        private int burstCommands;
        private Instant sustainedStarted;
        private int sustainedCommands;

        ConnectionState(ParticipantSession binding, String schemaVersion, Instant now) {
            this.binding = binding;
            this.schemaVersion = schemaVersion;
            this.lastActivity = now;
            this.burstStarted = now;
            this.sustainedStarted = now;
        }

        synchronized boolean reserve() {
            if (inFlight >= MAX_IN_FLIGHT_EVENTS) return false;
            inFlight++;
            return true;
        }

        synchronized void acknowledge(long sequence, Instant now) {
            lastActivity = now;
            if (sequence > lastAcknowledged) {
                lastAcknowledged = sequence;
                if (inFlight > 0) inFlight--;
            }
        }

        synchronized boolean acceptCommand(Instant now) {
            if (Duration.between(lastActivity, now).compareTo(IDLE_TIMEOUT) >= 0) return false;
            if (Duration.between(burstStarted, now).toSeconds() >= 1) {
                burstStarted = now;
                burstCommands = 0;
            }
            if (Duration.between(sustainedStarted, now).toSeconds() >= 60) {
                sustainedStarted = now;
                sustainedCommands = 0;
            }
            lastActivity = now;
            return ++burstCommands <= BURST_COMMAND_LIMIT && ++sustainedCommands <= SUSTAINED_COMMAND_LIMIT;
        }

        synchronized Instant lastActivity() {
            return lastActivity;
        }

        ParticipantSession binding() {
            return binding;
        }

        String schemaVersion() {
            return schemaVersion;
        }
    }

    public record UpgradeRequest(UUID connectionId, Map<String, String> headers, List<String> offeredSchemaVersions) {
        public UpgradeRequest {
            headers = Map.copyOf(headers == null ? Map.of() : headers);
            offeredSchemaVersions = List.copyOf(offeredSchemaVersions == null ? List.of() : offeredSchemaVersions);
        }
    }

    public record UpgradeResult(String schemaVersion, ParticipantSession session) {}

    public record AuthenticatedParticipant(UUID accountId, UUID participantId, UUID sessionId) {}

    public record ParticipantSession(UUID connectionId, UUID accountId, UUID participantId, UUID sessionId) {}

    public enum DispatchResult {
        APPLIED,
        DUPLICATE,
        ACKNOWLEDGED,
        STALE_SEQUENCE
    }

    public interface BearerTokenAuthenticator {
        AuthenticatedParticipant authenticate(String bearerToken);
    }

    public interface SchemaVersionNegotiator {
        String negotiate(List<String> offeredVersions);
    }

    public interface ParticipantSessionRegistry {
        ParticipantSession bindExactlyOne(UUID connectionId, UUID accountId, UUID participantId, UUID sessionId);

        default void touch(ParticipantSession session) {}

        void unbind(ParticipantSession session);
    }

    public interface StrictCommandDispatcher {
        DispatchResult dispatch(Object command, ParticipantSession session) throws Exception;
    }

    public static final class UpgradeRejected extends RuntimeException {
        public final int status;

        public UpgradeRejected(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    public static class ProtocolViolation extends RuntimeException {
        public ProtocolViolation(String message) {
            super(message);
        }
    }

    public static final class BackpressureExceeded extends ProtocolViolation {
        public BackpressureExceeded(String message) {
            super(message);
        }
    }
}
