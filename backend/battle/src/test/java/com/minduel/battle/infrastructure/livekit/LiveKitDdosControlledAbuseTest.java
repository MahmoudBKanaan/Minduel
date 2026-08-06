package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort.CloseRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Controlled in-process LiveKit admission exercise. It creates no network traffic or real rooms.
 */
class LiveKitDdosControlledAbuseTest {

    @Test
    void roomAndParticipantFloodsAreSafelyRejectedAndCapacityRecovers() {
        LiveKitMediaGrantAdapter adapter =
                new LiveKitMediaGrantAdapter(credentials(), fixedClock(), new ObjectMapper(), 2);
        UUID firstBattle = UUID.randomUUID();
        UUID secondBattle = UUID.randomUUID();
        UUID rejectedBattle = UUID.randomUUID();
        adapter.createRoom(room(firstBattle));
        adapter.createRoom(room(secondBattle));

        assertThrows(IllegalStateException.class, () -> adapter.createRoom(room(rejectedBattle)));
        assertEquals(2, adapter.activeRoomCount());
        assertTrue(adapter.hasRoom(firstBattle), "existing active rooms must survive new-room pressure");
        assertTrue(adapter.hasRoom(secondBattle));

        issue(adapter, firstBattle, "A:first", "A");
        issue(adapter, firstBattle, "B:first", "B");
        assertThrows(IllegalStateException.class, () -> issue(adapter, firstBattle, "C:intruder", "A"));
        assertEquals(2, adapter.activeIdentities(roomName(firstBattle)).size());

        adapter.closeRoom(new CloseRoomCommand(firstBattle, roomName(firstBattle)));
        adapter.createRoom(room(rejectedBattle));
        assertEquals(2, adapter.activeRoomCount(), "new-room admission must recover after capacity drains");
        assertTrue(adapter.hasRoom(secondBattle), "unrelated room integrity must be preserved");
    }

    @Test
    void excessiveGrantLifetimeIsRejectedBeforeRoomOrParticipantMutation() {
        LiveKitMediaGrantAdapter adapter =
                new LiveKitMediaGrantAdapter(credentials(), fixedClock(), new ObjectMapper(), 1);
        UUID battleId = UUID.randomUUID();
        adapter.createRoom(room(battleId));
        String identity = "A:" + battleId;
        Instant expires = fixedClock().instant().plus(Duration.ofMinutes(6));
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(identity, "A", roomName(battleId), expires);

        assertThrows(
                IllegalArgumentException.class,
                () -> new IssueParticipantGrantCommand(
                        battleId, roomName(battleId), identity, "A", Duration.ofMinutes(6), claims));
        assertEquals(0, adapter.activeIdentities(roomName(battleId)).size());
    }

    private static void issue(LiveKitMediaGrantAdapter adapter, UUID battleId, String identity, String seat) {
        Instant expires = fixedClock().instant().plus(Duration.ofMinutes(2));
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(identity, seat, roomName(battleId), expires);
        adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                battleId, roomName(battleId), identity, seat, Duration.ofMinutes(2), claims));
    }

    private static CreateRoomCommand room(UUID battleId) {
        return new CreateRoomCommand(battleId, roomName(battleId));
    }

    private static String roomName(UUID battleId) {
        return "battle-" + battleId;
    }

    private static Clock fixedClock() {
        return Clock.fixed(Instant.parse("2026-07-26T00:00:00Z"), ZoneOffset.UTC);
    }

    private static LiveKitCredentialSource credentials() {
        return () -> new LiveKitCredentials(
                "test-key",
                "test-secret",
                URI.create("wss://livekit.example.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.example.invalid:443")), "u", "p")));
    }
}
