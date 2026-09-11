package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaAdmissionPolicy;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.observability.MediaOperationalMetricService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class MediaAdmissionAndMetricsTest {
    @Test
    void killSwitchRejectsNewRoomsAndGrantsWithoutClosingAnActiveRoom() {
        MutableClock clock = new MutableClock();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MediaOperationalMetricService metrics = new MediaOperationalMetricService(registry);
        MediaAdmissionPolicy enabled = new MediaAdmissionPolicy(true, 1, 2, Duration.ofMinutes(30));
        LiveKitMediaGrantAdapter active = adapter(enabled, clock, metrics);
        UUID battleId = UUID.randomUUID();
        active.createRoom(new CreateRoomCommand(battleId, roomName(battleId)));

        MediaAdmissionPolicy disabled = new MediaAdmissionPolicy(false, 1, 2, Duration.ofMinutes(30));
        LiveKitMediaGrantAdapter stopped = adapter(disabled, clock, metrics);
        assertThrows(
                IllegalStateException.class,
                () -> stopped.createRoom(new CreateRoomCommand(UUID.randomUUID(), "mr_blocked")));
        assertEquals(1, active.activeRoomCount(), "KS-AUDIO must not terminate an already-active room");
        assertEquals(
                1.0,
                registry.get(MediaOperationalMetricService.ROOM_CREATION)
                        .tag("outcome", "rejected_kill_switch")
                        .counter()
                        .count());
    }

    @Test
    void enforcesRoomParticipantAndSessionBoundsAndPublishesMetrics() {
        MutableClock clock = new MutableClock();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MediaOperationalMetricService metrics = new MediaOperationalMetricService(registry);
        LiveKitMediaGrantAdapter adapter =
                adapter(new MediaAdmissionPolicy(true, 1, 2, Duration.ofMinutes(1)), clock, metrics);
        UUID battleId = UUID.randomUUID();
        adapter.createRoom(new CreateRoomCommand(battleId, roomName(battleId)));
        issue(adapter, clock, battleId, "mp_a", "A");
        issue(adapter, clock, battleId, "mp_b", "B");
        assertThrows(IllegalStateException.class, () -> issue(adapter, clock, battleId, "mp_c", "A"));

        clock.advance(Duration.ofMinutes(1));
        assertEquals(1, adapter.closeExpiredRooms());
        assertEquals(0, adapter.activeRoomCount());
        assertEquals(
                0.0,
                registry.get(MediaOperationalMetricService.ACTIVE_ROOMS).gauge().value());
        assertEquals(
                2.0,
                registry.get(MediaOperationalMetricService.GRANT_ISSUANCE)
                        .tag("outcome", "success")
                        .counter()
                        .count());
        assertEquals(
                1.0,
                registry.get(MediaOperationalMetricService.ROOM_CLEANUP)
                        .tag("outcome", "success")
                        .counter()
                        .count());
    }

    private static LiveKitMediaGrantAdapter adapter(
            MediaAdmissionPolicy policy, Clock clock, MediaOperationalMetricService metrics) {
        return new LiveKitMediaGrantAdapter(
                credentials(), clock, new ObjectMapper(), policy, LiveKitRoomServiceGateway.noOp(), metrics);
    }

    private static void issue(
            LiveKitMediaGrantAdapter adapter, Clock clock, UUID battleId, String identity, String seat) {
        Instant expiresAt = clock.instant().plusSeconds(120);
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(identity, seat, roomName(battleId), expiresAt);
        adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                battleId, roomName(battleId), identity, seat, Duration.ofSeconds(120), claims));
    }

    private static LiveKitCredentialSource credentials() {
        return () -> new LiveKitCredentials(
                "test-key",
                "test-secret-at-least-32-characters",
                URI.create("http://livekit:7880"),
                URI.create("ws://livekit:7880"),
                List.of(new IceServer(List.of(URI.create("turn:coturn:3478")), "user", "credential")));
    }

    private static String roomName(UUID battleId) {
        return "mr_" + battleId.toString().replace("-", "");
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-08-08T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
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
