package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.application.media.MediaGrantPort.ParticipantGrant;
import com.minduel.battle.application.media.MediaQualityEventService;
import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import com.minduel.battle.infrastructure.livekit.LiveKitMediaGrantAdapter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1370: force TURN/TLS ICE path and verify audio-capable grant (KB TURN fallback).
 */
@DisplayName("1370 TurnOnlyMedia")
final class TurnOnlyMediaTest {
    private static final Instant T0 = Instant.parse("2026-07-27T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    @Test
    void forceTurnTlsIceServersAndAudioOnlyGrant() throws Exception {
        URI turnTls = URI.create("turns:127.0.0.1:5349?transport=tcp");
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "k",
                "s",
                URI.create("wss://127.0.0.1:7880"),
                // Force TURN/TLS only — no host/srflx stun URLs
                List.of(new IceServer(List.of(turnTls), "minduel-local", "synthetic-local-turn-password")));

        LiveKitMediaGrantAdapter adapter = new LiveKitMediaGrantAdapter(credentials, CLOCK);
        UUID battleId = UUID.randomUUID();
        String roomName = "battle-" + battleId;
        adapter.createRoom(new CreateRoomCommand(battleId, roomName));

        Instant exp = T0.plusSeconds(120);
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("A:" + battleId, "A", roomName, exp);
        ParticipantGrant grant = adapter.issueParticipantGrant(new IssueParticipantGrantCommand(
                battleId, roomName, "A:" + battleId, "A", Duration.ofSeconds(120), claims));

        assertEquals(1, grant.iceServers().size());
        IceServer ice = grant.iceServers().get(0);
        assertEquals(1, ice.urls().size());
        assertEquals("turns", ice.urls().get(0).getScheme());
        assertEquals(5349, ice.urls().get(0).getPort());
        assertTrue(ice.urls().get(0).toString().contains("transport=tcp")
                || ice.urls().get(0).getPort() == 5349);
        assertFalse(ice.urls().stream().anyMatch(u -> "stun".equalsIgnoreCase(u.getScheme())));
        assertFalse(ice.urls().stream().anyMatch(u -> "turn".equalsIgnoreCase(u.getScheme())
                && u.getPort() == 3478
                && !u.getScheme().startsWith("turns")));

        // Audio-capable publish/subscribe claims
        assertTrue(claims.canPublishAudio());
        assertTrue(claims.canSubscribe());
        assertFalse(claims.canRecord());
        assertFalse(claims.canEgress());
        assertNotNullToken(grant.participantToken());

        // Quality path may record RELAY ICE without audio content
        MediaQualityEventService quality = new MediaQualityEventService(CLOCK);
        quality.record(
                battleId,
                UUID.randomUUID(),
                T0,
                80,
                4.0,
                0.01,
                IceCandidateType.RELAY,
                0);
        assertEquals(IceCandidateType.RELAY, quality.samplesForBattle(battleId).get(0).iceCandidateType());
    }

    @Test
    void coturnConfigExposesTls5349AndRestrictedRelay() throws Exception {
        String conf = readCoturnConfig();
        assertTrue(conf.contains("tls-listening-port=5349"));
        assertTrue(conf.contains("listening-port=3478"));
        assertTrue(conf.contains("lt-cred-mech"));
        assertTrue(conf.contains("stale-nonce=300"));
        assertTrue(conf.contains("min-port=49160"));
        assertTrue(conf.contains("max-port=49200"));
    }

    private static void assertNotNullToken(String token) {
        assertTrue(token != null && token.split("\\.").length == 3);
    }

    private static String readCoturnConfig() throws Exception {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 10 && current != null; i++) {
            Path candidate = current.resolve("infrastructure/coturn/turnserver.local.conf");
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            Path minduel = current.resolve("minduel/infrastructure/coturn/turnserver.local.conf");
            if (Files.isRegularFile(minduel)) {
                return Files.readString(minduel, StandardCharsets.UTF_8);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("coturn config not found");
    }
}
