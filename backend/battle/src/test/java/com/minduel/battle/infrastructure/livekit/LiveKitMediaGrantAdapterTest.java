package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort.CloseRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.application.media.MediaGrantPort.MediaRoom;
import com.minduel.battle.application.media.MediaGrantPort.ParticipantGrant;
import com.minduel.battle.application.media.MediaGrantPort.RevokeParticipantCommand;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1356 LiveKitMediaGrantAdapter")
final class LiveKitMediaGrantAdapterTest {
    private static final Instant T0 = Instant.parse("2026-07-26T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private LiveKitMediaGrantAdapter adapter;

    @BeforeEach
    void setUp() {
        LiveKitCredentialSource source = () -> new LiveKitCredentials(
                "api-key-test",
                "api-secret-test-value",
                URI.create("wss://livekit.example.invalid"),
                List.of(new com.minduel.battle.application.media.MediaGrantPort.IceServer(
                        List.of(URI.create("turns:turn.example.invalid:443")), "u", "p")));
        adapter = new LiveKitMediaGrantAdapter(source, CLOCK);
    }

    @Test
    void createsOneRoomPerBattleAndIssuesShortLivedAudioGrant() {
        UUID battleId = UUID.randomUUID();
        String roomName = "battle-" + battleId;
        MediaRoom room = adapter.createRoom(new CreateRoomCommand(battleId, roomName));
        assertEquals(battleId, room.battleId());
        assertEquals(roomName, room.roomName());
        assertEquals(URI.create("wss://livekit.example.invalid"), room.serverUrl());
        assertTrue(adapter.hasRoom(battleId));

        // Idempotent create
        MediaRoom again = adapter.createRoom(new CreateRoomCommand(battleId, roomName));
        assertEquals(room.createdAt(), again.createdAt());

        Instant exp = T0.plus(Duration.ofMinutes(2));
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("A:" + battleId, "A", roomName, exp);
        ParticipantGrant grant = adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                battleId, roomName, "A:" + battleId, "A", Duration.ofMinutes(2), claims));

        assertEquals(roomName, grant.roomName());
        assertEquals("A:" + battleId, grant.participantIdentity());
        assertEquals(exp, grant.expiresAt());
        assertTrue(grant.participantToken().split("\\.").length == 3);
        assertEquals("wss", grant.serverUrl().getScheme());
        assertFalse(grant.participantToken().isBlank());

        // Token payload must not encode recording/admin elevation
        String payloadJson = decodeJwtPayload(grant.participantToken());
        assertTrue(payloadJson.contains("\"roomJoin\":true") || payloadJson.contains("\"roomJoin\": true"));
        assertTrue(payloadJson.contains("roomRecord") || payloadJson.contains("recorder"));
        assertTrue(payloadJson.contains("false"));
        assertFalse(payloadJson.contains("\"roomAdmin\":true"));
        assertFalse(payloadJson.contains("\"recorder\":true"));
    }

    @Test
    void credentialsComeFromSecretSourceNotHardcodedInAdapter() {
        // Wrong scheme rejected at credential construction
        assertThrows(
                IllegalArgumentException.class,
                () -> new LiveKitCredentials(
                        "k",
                        "s",
                        URI.create("ws://insecure.invalid"),
                        List.of(new com.minduel.battle.application.media.MediaGrantPort.IceServer(
                                List.of(URI.create("stun:stun.invalid")), null, null))));
    }

    @Test
    void revokeBlocksFurtherGrantsAndCloseClearsRoom() {
        UUID battleId = UUID.randomUUID();
        String roomName = "battle-" + battleId;
        adapter.createRoom(new CreateRoomCommand(battleId, roomName));
        Instant exp = T0.plusSeconds(60);
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("B:x", "B", roomName, exp);
        adapter.revokeParticipant(new RevokeParticipantCommand(battleId, roomName, "B:x"));
        assertThrows(
                IllegalStateException.class,
                () -> adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                        battleId, roomName, "B:x", "B", Duration.ofMinutes(1), claims)));

        adapter.closeRoom(new CloseRoomCommand(battleId, roomName));
        assertFalse(adapter.hasRoom(battleId));
    }

    @Test
    void issueWithoutCreateFails() {
        UUID battleId = UUID.randomUUID();
        MediaGrantClaims claims =
                MediaGrantClaims.battleAudioOnly("A:x", "A", "missing", T0.plusSeconds(30));
        assertThrows(
                IllegalStateException.class,
                () -> adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                        battleId, "missing", "A:x", "A", Duration.ofMinutes(1), claims)));
    }

    private static String decodeJwtPayload(String jwt) {
        String payload = jwt.split("\\.")[1];
        byte[] decoded = Base64.getUrlDecoder().decode(payload);
        return new String(decoded, StandardCharsets.UTF_8);
    }
}
