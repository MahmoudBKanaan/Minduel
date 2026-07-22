package com.minduel.battle.application.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.MediaGrantPort.CloseRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.application.media.MediaGrantPort.RevokeParticipantCommand;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1355 MediaGrantPort contracts")
final class MediaGrantPortTest {

    @Test
    void createRoomCommandValidatesRoomName() {
        UUID battleId = UUID.randomUUID();
        assertEquals(battleId, new CreateRoomCommand(battleId, "battle-x").battleId());
        assertThrows(NullPointerException.class, () -> new CreateRoomCommand(null, "r"));
        assertThrows(IllegalArgumentException.class, () -> new CreateRoomCommand(battleId, " "));
        assertThrows(
                IllegalArgumentException.class, () -> new CreateRoomCommand(battleId, "x".repeat(129)));
    }

    @Test
    void issueGrantCommandRequiresMatchingClaimsAndBoundedTtl() {
        UUID battleId = UUID.randomUUID();
        Instant exp = Instant.parse("2026-07-26T00:05:00Z");
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly("A:id", "A", "room-1", exp);
        IssueParticipantGrantCommand command = new IssueParticipantGrantCommand(
                battleId, "room-1", "A:id", "A", Duration.ofMinutes(2), claims);
        assertEquals("room-1", command.roomName());

        assertThrows(
                IllegalArgumentException.class,
                () -> new IssueParticipantGrantCommand(
                        battleId, "room-1", "A:id", "A", Duration.ZERO, claims));
        assertThrows(
                IllegalArgumentException.class,
                () -> new IssueParticipantGrantCommand(
                        battleId,
                        "other-room",
                        "A:id",
                        "A",
                        Duration.ofMinutes(1),
                        claims));
    }

    @Test
    void revokeAndCloseCommandsRequireIdentifiers() {
        UUID battleId = UUID.randomUUID();
        assertEquals(battleId, new RevokeParticipantCommand(battleId, "r", "id").battleId());
        assertEquals(battleId, new CloseRoomCommand(battleId, "r").battleId());
        assertThrows(NullPointerException.class, () -> new CloseRoomCommand(null, "r"));
        assertThrows(NullPointerException.class, () -> new RevokeParticipantCommand(battleId, null, "id"));
    }

    @Test
    void portDeclaresRequiredOperations() throws Exception {
        assertTrue(MediaGrantPort.class.isInterface());
        var names = java.util.Arrays.stream(MediaGrantPort.class.getDeclaredMethods())
                .map(java.lang.reflect.Method::getName)
                .toList();
        assertTrue(names.contains("createRoom"));
        assertTrue(names.contains("issueParticipantGrant"));
        assertTrue(names.contains("revokeParticipant"));
        assertTrue(names.contains("closeRoom"));
    }
}
