package com.minduel.battle.api.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.battle.api.ws.command.AckCommand;
import com.minduel.battle.api.ws.command.WebSocketCommandObjectMapper;
import com.minduel.battle.infrastructure.ws.ReplayBufferRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

final class BattleWebSocketTwoClientIntegrationTest {
    @Test
    void twoClientsReceiveSameMonotonicSequenceAsRecipientSpecificProjections() {
        UUID battleId = UUID.randomUUID();
        Client first = new Client();
        Client second = new Client();
        AtomicLong sequence = new AtomicLong(-1);
        List<BattleEventPublisher.RecipientProjection> delivered = new ArrayList<>();
        var publisher = new BattleEventPublisher(
                ignored -> sequence.incrementAndGet(),
                ignored -> List.of(first.recipient(), second.recipient()),
                (event, recipient, battle, current, time, correlation) -> new BattleEventPublisher.RecipientProjection(
                        battle,
                        current,
                        recipient.participantId(),
                        "1.0",
                        "{\"recipient\":\"" + recipient.participantId() + "\"}"),
                projection -> {},
                (recipient, projection) -> delivered.add(projection));

        assertEquals(
                0, publisher.publish(battleId, "event-one", UUID.randomUUID()).sequence());
        assertEquals(
                1, publisher.publish(battleId, "event-two", UUID.randomUUID()).sequence());
        assertEquals(
                List.of(0L, 0L, 1L, 1L),
                delivered.stream()
                        .map(BattleEventPublisher.RecipientProjection::sequence)
                        .toList());
        assertEquals(
                2,
                delivered.stream()
                        .map(BattleEventPublisher.RecipientProjection::recipientParticipantId)
                        .distinct()
                        .count());
    }

    @Test
    void ackDuplicateCommandAndBackpressureAreConnectionScoped() throws Exception {
        Client first = new Client();
        Client second = new Client();
        Set<UUID> commandIds = new HashSet<>();
        WebSocketGateway gateway = gateway(first, second, (command, session) -> {
            UUID id = ((AckCommand) command).clientCommandId();
            return commandIds.add(id)
                    ? WebSocketGateway.DispatchResult.ACKNOWLEDGED
                    : WebSocketGateway.DispatchResult.DUPLICATE;
        });
        upgrade(gateway, first, "first-token");
        upgrade(gateway, second, "second-token");
        UUID commandId = UUID.randomUUID();
        String command = ack(commandId, UUID.randomUUID(), 0, 0);
        assertEquals(WebSocketGateway.DispatchResult.ACKNOWLEDGED, gateway.onTextFrame(first.connectionId, command));
        assertEquals(WebSocketGateway.DispatchResult.DUPLICATE, gateway.onTextFrame(first.connectionId, command));

        for (int index = 0; index < WebSocketGateway.MAX_IN_FLIGHT_EVENTS; index++)
            gateway.reserveOutbound(second.connectionId);
        // At the in-flight ceiling, one ack frees a slot without closing the connection.
        gateway.acknowledgeOutbound(second.connectionId, 0);
        gateway.reserveOutbound(second.connectionId);
        // Exceeding again disconnects only the backpressured connection.
        assertThrows(WebSocketGateway.BackpressureExceeded.class, () -> gateway.reserveOutbound(second.connectionId));
        // Client A remains authenticated and bound (connection-scoped isolation).
        assertEquals(WebSocketGateway.DispatchResult.DUPLICATE, gateway.onTextFrame(first.connectionId, command));
    }

    @Test
    void reconnectReplaysContiguousRecipientEventsAndFallsBackToRestSnapshot() {
        InMemoryRedis redis = new InMemoryRedis();
        ReplayBufferRepository repository = new ReplayBufferRepository(redis, 3);
        UUID battleId = UUID.randomUUID();
        Client first = new Client();
        Client second = new Client();
        repository.append(battleId, first.participantId, 0, "1.0", "{\"sequence\":0}");
        repository.append(battleId, first.participantId, 1, "1.0", "{\"sequence\":1}");
        repository.append(battleId, second.participantId, 0, "1.0", "{\"recipient\":\"second\"}");

        var replay = repository.replayAfter(battleId, first.participantId, 0, "1.0");
        assertEquals(ReplayBufferRepository.Mode.REPLAY, replay.mode());
        assertEquals(
                List.of(1L),
                replay.events().stream()
                        .map(ReplayBufferRepository.StoredEvent::sequence)
                        .toList());
        assertEquals(
                ReplayBufferRepository.Mode.REST_SNAPSHOT_REQUIRED,
                repository.replayAfter(battleId, UUID.randomUUID(), 0, "1.0").mode());
        redis.unavailable = true;
        assertEquals(
                ReplayBufferRepository.SnapshotReason.REDIS_UNAVAILABLE,
                repository.replayAfter(battleId, first.participantId, 0, "1.0").snapshotReason());
    }

    private WebSocketGateway gateway(Client first, Client second, WebSocketGateway.StrictCommandDispatcher dispatcher) {
        Map<String, Client> tokens = Map.of("first-token", first, "second-token", second);
        return new WebSocketGateway(
                token -> {
                    Client client = tokens.get(token);
                    if (client == null) throw new WebSocketGateway.UpgradeRejected(401, "Invalid token");
                    return new WebSocketGateway.AuthenticatedParticipant(
                            client.accountId, client.participantId, client.sessionId);
                },
                offered -> {
                    if (!offered.contains("1.0"))
                        throw new WebSocketGateway.UpgradeRejected(426, "No supported schema");
                    return "1.0";
                },
                new WebSocketGateway.ParticipantSessionRegistry() {
                    private final Set<UUID> boundSessions = new HashSet<>();

                    public WebSocketGateway.ParticipantSession bindExactlyOne(
                            UUID connection, UUID account, UUID participant, UUID session) {
                        if (!boundSessions.add(session))
                            throw new WebSocketGateway.UpgradeRejected(409, "Session already bound");
                        return new WebSocketGateway.ParticipantSession(connection, account, participant, session);
                    }

                    public void unbind(WebSocketGateway.ParticipantSession session) {
                        boundSessions.remove(session.sessionId());
                    }
                },
                dispatcher,
                new WebSocketCommandObjectMapper());
    }

    private void upgrade(WebSocketGateway gateway, Client client, String token) {
        gateway.upgrade(new WebSocketGateway.UpgradeRequest(
                client.connectionId, Map.of("Authorization", "Bearer " + token), List.of("1.0")));
    }

    private String ack(UUID commandId, UUID battleId, long expected, long acknowledged) {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"" + commandId
                + "\",\"type\":\"ACK\",\"battleId\":\"" + battleId
                + "\",\"expectedSequence\":" + expected + ",\"sentAt\":\""
                + OffsetDateTime.parse("2026-07-19T00:30:00Z")
                + "\",\"payload\":{\"acknowledgedSequence\":" + acknowledged + "}}";
    }

    private static final class Client {
        private final UUID connectionId = UUID.randomUUID();
        private final UUID accountId = UUID.randomUUID();
        private final UUID participantId = UUID.randomUUID();
        private final UUID sessionId = UUID.randomUUID();

        private BattleEventPublisher.Recipient recipient() {
            return new BattleEventPublisher.Recipient(accountId, participantId, sessionId);
        }
    }

    private static final class InMemoryRedis implements ReplayBufferRepository.RedisListPort {
        private final Map<String, List<String>> values = new HashMap<>();
        private boolean unavailable;

        public void appendAndTrim(String key, String value, int maximumEntries) {
            List<String> entries = values.computeIfAbsent(key, ignored -> new ArrayList<>());
            entries.add(value);
            while (entries.size() > maximumEntries) entries.remove(0);
        }

        public List<String> readAll(String key) {
            if (unavailable) throw new IllegalStateException("Redis unavailable");
            return List.copyOf(values.getOrDefault(key, List.of()));
        }
    }
}
