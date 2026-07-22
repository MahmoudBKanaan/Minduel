package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.MediaGrantClaims;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1366: media grant claims are audio-only and never include egress/recording.
 */
@DisplayName("1366 MediaGrantClaims audio-only")
final class MediaGrantClaimsTest {
    private static final Instant EXP = Instant.parse("2026-07-26T18:00:00Z");

    @Test
    void audioOnlyPermissionsAreGranted() {
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("A:user", "A", "battle-room", EXP);
        assertTrue(claims.roomJoin());
        assertTrue(claims.canPublishAudio());
        assertTrue(claims.canSubscribe());
        assertEquals("A", claims.seat());
        assertEquals("battle-room", claims.roomName());
        assertEquals("A:user", claims.participantIdentity());
        assertEquals(EXP, claims.expiresAt());
    }

    @Test
    void noEgressRecordingOrAdminGrants() {
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("B:user", "B", "room", EXP);
        assertFalse(claims.canRecord());
        assertFalse(claims.canEgress());
        assertFalse(claims.roomAdmin());

        Map<String, Object> wire = claims.toLiveKitVideoGrantMap();
        assertEquals(false, wire.get("roomRecord"));
        assertEquals(false, wire.get("roomAdmin"));
        assertEquals(false, wire.get("roomCreate"));
        assertEquals(false, wire.get("ingressAdmin"));
        assertEquals(false, wire.get("recorder"));
        assertEquals(false, wire.get("canPublishData"));
        assertEquals(true, wire.get("canPublish"));
        assertEquals(true, wire.get("canSubscribe"));
        assertEquals(true, wire.get("roomJoin"));
    }

    @Test
    void constructorRejectsElevatedPrivileges() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaGrantClaims(true, true, true, "id", "A", "r", EXP, true, false, false));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaGrantClaims(true, true, true, "id", "A", "r", EXP, false, true, false));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaGrantClaims(true, true, true, "id", "A", "r", EXP, false, false, true));
    }
}
