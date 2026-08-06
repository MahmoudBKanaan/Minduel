package com.minduel.battle.api.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.WebSocketCommandObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class WebSocketDdosControlledAbuseTest {

    @Test
    void commandFloodIsBoundedDoesNotApplyRejectedCommandsAndRecovers() {
        Instant start = Instant.parse("2026-07-26T00:00:00Z");
        WebSocketGateway.ConnectionState state = state(start);
        AtomicInteger durableTransitions = new AtomicInteger();

        for (int second = 0; second < 6; second++) {
            for (int command = 0; command < WebSocketGateway.BURST_COMMAND_LIMIT; command++) {
                if (state.acceptCommand(start.plusSeconds(second))) {
                    durableTransitions.incrementAndGet();
                }
            }
        }
        assertEquals(WebSocketGateway.SUSTAINED_COMMAND_LIMIT, durableTransitions.get());
        assertFalse(state.acceptCommand(start.plusSeconds(6)));
        assertEquals(
                WebSocketGateway.SUSTAINED_COMMAND_LIMIT,
                durableTransitions.get(),
                "rejected commands must not change durable battle state");

        assertTrue(state.acceptCommand(start.plusSeconds(61)), "quota must recover after the attack window");
    }

    @Test
    void frameBackpressureAndIdleStateAreBounded() {
        Instant start = Instant.parse("2026-07-26T00:00:00Z");
        WebSocketGateway.ConnectionState state = state(start);

        for (int event = 0; event < WebSocketGateway.MAX_IN_FLIGHT_EVENTS; event++) {
            assertTrue(state.reserve());
        }
        assertFalse(state.reserve());
        Instant afterAck = start.plusSeconds(1);
        state.acknowledge(1, afterAck);
        assertTrue(state.reserve());

        // Idle is measured from lastActivity (updated by acknowledge), not connection open.
        assertFalse(state.acceptCommand(afterAck.plus(WebSocketGateway.IDLE_TIMEOUT)));
    }

    @Test
    void unauthenticatedAndExcessConnectionsAreRejectedAndCapacityRecovers() {
        Instant start = Instant.parse("2026-07-26T00:00:00Z");
        UUID accountId = UUID.randomUUID();
        AtomicInteger durableTransitions = new AtomicInteger();
        AtomicInteger boundSessions = new AtomicInteger();
        WebSocketGateway gateway = gateway(start, accountId, durableTransitions, boundSessions);

        assertThrows(
                WebSocketGateway.UpgradeRejected.class, () -> gateway.upgrade(upgrade(UUID.randomUUID(), Map.of())));
        assertEquals(0, durableTransitions.get());
        assertEquals(0, boundSessions.get());

        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        gateway.upgrade(upgrade(first, Map.of("Authorization", "Bearer valid")));
        gateway.upgrade(upgrade(second, Map.of("Authorization", "Bearer valid")));
        WebSocketGateway.UpgradeRejected capped = assertThrows(
                WebSocketGateway.UpgradeRejected.class,
                () -> gateway.upgrade(upgrade(UUID.randomUUID(), Map.of("Authorization", "Bearer valid"))));
        assertEquals(429, capped.status);
        assertEquals(2, gateway.retainedConnectionCount());
        assertEquals(2, boundSessions.get());

        gateway.close(first);
        gateway.upgrade(upgrade(UUID.randomUUID(), Map.of("Authorization", "Bearer valid")));
        assertEquals(2, gateway.retainedConnectionCount(), "capacity must recover after a connection closes");
        assertEquals(2, boundSessions.get());
    }

    @Test
    void oversizedFramesAndBackpressureDisconnectBeforeDurableMutation() {
        Instant start = Instant.parse("2026-07-26T00:00:00Z");
        UUID accountId = UUID.randomUUID();
        AtomicInteger durableTransitions = new AtomicInteger();
        AtomicInteger boundSessions = new AtomicInteger();
        WebSocketGateway gateway = gateway(start, accountId, durableTransitions, boundSessions);
        UUID oversizedConnection = UUID.randomUUID();
        gateway.upgrade(upgrade(oversizedConnection, Map.of("Authorization", "Bearer valid")));

        assertThrows(
                WebSocketGateway.ProtocolViolation.class,
                () -> gateway.onTextFrame(
                        oversizedConnection, "x".repeat(WebSocketCommandObjectMapper.MAX_TEXT_FRAME_BYTES + 1)));
        assertEquals(0, gateway.retainedConnectionCount());
        assertEquals(0, boundSessions.get());
        assertEquals(0, durableTransitions.get());

        UUID slowConsumer = UUID.randomUUID();
        gateway.upgrade(upgrade(slowConsumer, Map.of("Authorization", "Bearer valid")));
        for (int event = 0; event < WebSocketGateway.MAX_IN_FLIGHT_EVENTS; event++) {
            gateway.reserveOutbound(slowConsumer);
        }
        assertThrows(WebSocketGateway.BackpressureExceeded.class, () -> gateway.reserveOutbound(slowConsumer));
        assertEquals(0, gateway.retainedConnectionCount());
        assertEquals(0, boundSessions.get());
        assertEquals(0, durableTransitions.get());
    }

    private static WebSocketGateway gateway(
            Instant now, UUID accountId, AtomicInteger durableTransitions, AtomicInteger boundSessions) {
        MutableClock clock = new MutableClock(now);
        return new WebSocketGateway(
                token -> {
                    if (!"valid".equals(token)) {
                        throw new WebSocketGateway.UpgradeRejected(401, "Invalid token");
                    }
                    return new WebSocketGateway.AuthenticatedParticipant(
                            accountId, UUID.randomUUID(), UUID.randomUUID());
                },
                offered -> {
                    if (!offered.contains("1")) {
                        throw new WebSocketGateway.UpgradeRejected(426, "No supported schema");
                    }
                    return "1";
                },
                new WebSocketGateway.ParticipantSessionRegistry() {
                    @Override
                    public WebSocketGateway.ParticipantSession bindExactlyOne(
                            UUID connectionId, UUID boundAccount, UUID participantId, UUID sessionId) {
                        boundSessions.incrementAndGet();
                        return new WebSocketGateway.ParticipantSession(
                                connectionId, boundAccount, participantId, sessionId);
                    }

                    @Override
                    public void unbind(WebSocketGateway.ParticipantSession session) {
                        boundSessions.decrementAndGet();
                    }
                },
                (command, session) -> {
                    durableTransitions.incrementAndGet();
                    return WebSocketGateway.DispatchResult.APPLIED;
                },
                new WebSocketCommandObjectMapper(),
                clock);
    }

    private static WebSocketGateway.UpgradeRequest upgrade(UUID connectionId, Map<String, String> headers) {
        return new WebSocketGateway.UpgradeRequest(connectionId, headers, List.of("1"));
    }

    private static WebSocketGateway.ConnectionState state(Instant now) {
        UUID account = UUID.randomUUID();
        return new WebSocketGateway.ConnectionState(
                new WebSocketGateway.ParticipantSession(
                        UUID.randomUUID(), account, UUID.randomUUID(), UUID.randomUUID()),
                "1",
                now);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
