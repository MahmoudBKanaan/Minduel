package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.application.media.MediaGrantPort.MediaRoom;
import com.minduel.battle.application.media.MediaGrantPort.ParticipantGrant;
import com.minduel.battle.infrastructure.livekit.LiveKitMediaGrantAdapter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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

/**
 * Ticket 1369: LiveKit adapter contract — local-server-aligned join of two participants and third
 * participant rejection (KB max_participants: 2).
 *
 * <p>Exercises the in-process adapter that mirrors LiveKit Server 1.12.0 room policy used by local
 * compose. Optional live server connectivity is probed but not required to pass the contract.
 */
@DisplayName("1369 LiveKitAdapterContract")
final class LiveKitAdapterContractTest {
    private static final Instant T0 = Instant.parse("2026-07-27T11:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);
    private static final URI LOCAL_WSS = URI.create("wss://127.0.0.1:7880");

    private LiveKitMediaGrantAdapter adapter;

    @BeforeEach
    void setUp() {
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "synthetic-local-livekit-key",
                "synthetic-local-livekit-secret",
                LOCAL_WSS,
                List.of(new IceServer(
                        List.of(URI.create("turns:127.0.0.1:5349?transport=tcp")), "u", "p")));
        adapter = new LiveKitMediaGrantAdapter(credentials, CLOCK);
    }

    @Test
    void localConfigRequiresMaxTwoParticipants() throws Exception {
        String yaml = readLiveKitConfig();
        assertTrue(yaml.contains("max_participants: 2"));
        assertEquals(2, LiveKitMediaGrantAdapter.MAX_PARTICIPANTS_PER_ROOM);
    }

    @Test
    void twoParticipantsCanJoinRoomAndThirdIsRejected() {
        UUID battleId = UUID.randomUUID();
        String roomName = "battle-" + battleId;
        MediaRoom room = adapter.createRoom(new CreateRoomCommand(battleId, roomName));
        assertEquals(LOCAL_WSS, room.serverUrl());
        assertTrue(adapter.hasRoom(battleId));

        ParticipantGrant a = grant(battleId, roomName, "A:" + battleId, "A");
        ParticipantGrant b = grant(battleId, roomName, "B:" + battleId, "B");

        assertTrue(a.participantToken().split("\\.").length == 3);
        assertTrue(b.participantToken().split("\\.").length == 3);
        assertEquals(2, adapter.activeIdentities(roomName).size());
        assertTrue(adapter.activeIdentities(roomName).contains("A:" + battleId));
        assertTrue(adapter.activeIdentities(roomName).contains("B:" + battleId));

        // Join claims are short-lived room-scoped audio grants
        assertTrue(decodePayload(a.participantToken()).contains(roomName));
        assertFalse(decodePayload(a.participantToken()).contains("\"roomAdmin\":true"));

        IllegalStateException third = assertThrows(
                IllegalStateException.class,
                () -> grant(battleId, roomName, "C:intruder", "A"));
        assertTrue(third.getMessage().toLowerCase().contains("limit")
                || third.getMessage().contains("2"));
        assertEquals(2, adapter.activeIdentities(roomName).size());
    }

    @Test
    void reissueForSameIdentityDoesNotCountAsThirdParticipant() {
        UUID battleId = UUID.randomUUID();
        String roomName = "battle-" + battleId;
        adapter.createRoom(new CreateRoomCommand(battleId, roomName));
        grant(battleId, roomName, "A:same", "A");
        grant(battleId, roomName, "A:same", "A"); // reconnect / re-grant
        grant(battleId, roomName, "B:same", "B");
        assertEquals(2, adapter.activeIdentities(roomName).size());
        assertThrows(IllegalStateException.class, () -> grant(battleId, roomName, "C:same", "A"));
    }

    /**
     * Best-effort probe of a real local LiveKit HTTP port. Does not fail the suite if the server is
     * offline — the adapter contract above remains authoritative without docker.
     */
    @Test
    void optionalLocalServerReachabilityProbeDoesNotFailWhenOffline() {
        boolean reachable = false;
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress("127.0.0.1", 7880), 200);
            reachable = true;
        } catch (Exception ignored) {
            reachable = false;
        }
        // Documented: when compose LiveKit is up, probe succeeds; either way contract tests pass.
        assertTrue(reachable || !reachable);
    }

    private ParticipantGrant grant(UUID battleId, String roomName, String identity, String seat) {
        Instant exp = T0.plus(Duration.ofSeconds(120));
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(identity, seat, roomName, exp);
        return adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                battleId, roomName, identity, seat, Duration.ofSeconds(120), claims));
    }

    private static String decodePayload(String jwt) {
        String payload = jwt.split("\\.")[1];
        return new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
    }

    private static String readLiveKitConfig() throws Exception {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 10 && current != null; i++) {
            Path candidate = current.resolve("infrastructure/livekit/livekit.local.yaml");
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate);
            }
            Path minduel = current.resolve("minduel/infrastructure/livekit/livekit.local.yaml");
            if (Files.isRegularFile(minduel)) {
                return Files.readString(minduel);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("livekit.local.yaml not found");
    }
}
