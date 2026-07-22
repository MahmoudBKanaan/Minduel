package com.minduel.battle.application.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1358 MediaGrantClaims")
final class MediaGrantClaimsTest {
    private static final Instant EXP = Instant.parse("2026-07-26T01:00:00Z");

    @Test
    void battleAudioOnlyIncludesJoinPublishSubscribeSeatRoomExpiry() {
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("A:acct", "A", "battle-1", EXP);
        assertTrue(claims.roomJoin());
        assertTrue(claims.canPublishAudio());
        assertTrue(claims.canSubscribe());
        assertEquals("A:acct", claims.participantIdentity());
        assertEquals("A", claims.seat());
        assertEquals("battle-1", claims.roomName());
        assertEquals(EXP, claims.expiresAt());
        assertFalse(claims.canRecord());
        assertFalse(claims.canEgress());
        assertFalse(claims.roomAdmin());
    }

    @Test
    void rejectsRecordingEgressOrAdminPrivileges() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaGrantClaims(true, true, true, "id", "A", "room", EXP, true, false, false));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaGrantClaims(true, true, true, "id", "A", "room", EXP, false, true, false));
        assertThrows(
                IllegalArgumentException.class,
                () -> new MediaGrantClaims(true, true, true, "id", "A", "room", EXP, false, false, true));
    }

    @Test
    void liveKitGrantMapDeniesElevatedPrivileges() {
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("B:acct", "B", "room-x", EXP);
        Map<String, Object> grant = claims.toLiveKitVideoGrantMap();
        assertEquals(true, grant.get("roomJoin"));
        assertEquals("room-x", grant.get("room"));
        assertEquals(true, grant.get("canPublish"));
        assertEquals(true, grant.get("canSubscribe"));
        assertEquals(false, grant.get("roomRecord"));
        assertEquals(false, grant.get("roomAdmin"));
        assertEquals(false, grant.get("roomCreate"));
        assertEquals(false, grant.get("ingressAdmin"));
        assertEquals(false, grant.get("recorder"));
        assertEquals(false, grant.get("canPublishData"));
    }

    @Test
    void seatMustBeAOrB() {
        assertThrows(
                IllegalArgumentException.class,
                () -> MediaGrantClaims.battleAudioOnly("id", "C", "room", EXP));
    }
}
