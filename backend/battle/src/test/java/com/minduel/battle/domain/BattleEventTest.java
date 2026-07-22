package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.BattleEvent.BattleCreated;
import com.minduel.battle.domain.BattleEvent.PeerScoreLocked;
import com.minduel.battle.domain.BattleEvent.ScoresRevealed;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BattleEventTest {
    private static final Instant NOW = Instant.parse("2026-07-21T16:00:00Z");

    @Test
    void immutableVersionedEventsCarrySequenceAndServerTime() {
        UUID battleId = UUID.randomUUID();
        BattleCreated created = new BattleCreated(
                "1.0",
                UUID.randomUUID(),
                battleId,
                1L,
                NOW,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "en",
                null,
                UUID.randomUUID(),
                UUID.randomUUID());
        assertEquals("BATTLE_CREATED", created.eventType());
        assertEquals(1L, created.sequence());
        assertEquals(NOW, created.occurredAt());
        assertEquals("1.0", created.schemaVersion());
        assertTrue(created instanceof BattleEvent);
    }

    @Test
    void peerScoreLockedDoesNotEmbedScoreValue() {
        PeerScoreLocked locked = new PeerScoreLocked(
                "1.0",
                UUID.randomUUID(),
                UUID.randomUUID(),
                5L,
                NOW,
                UUID.randomUUID(),
                1,
                UUID.randomUUID(),
                UUID.randomUUID());
        assertEquals("PEER_SCORE_LOCKED", locked.eventType());
        assertTrue(
                java.util.Arrays.stream(PeerScoreLocked.class.getRecordComponents())
                        .noneMatch(c -> c.getName().equals("score") || c.getName().equals("value")));
    }

    @Test
    void scoresRevealedValidatesRange() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ScoresRevealed(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        6L,
                        NOW,
                        UUID.randomUUID(),
                        1,
                        11,
                        5));
    }

    @Test
    void rejectsInvalidSchemaVersionOrNegativeSequence() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new BattleCreated(
                        "v1",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        0,
                        NOW,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "en",
                        null,
                        UUID.randomUUID(),
                        UUID.randomUUID()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new BattleCreated(
                        "1.0",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        -1,
                        NOW,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "en",
                        null,
                        UUID.randomUUID(),
                        UUID.randomUUID()));
    }
}
