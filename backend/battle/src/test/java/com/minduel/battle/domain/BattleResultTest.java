package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BattleResultTest {
    private static final Instant T0 = Instant.parse("2026-07-22T19:00:00Z");

    @Test
    void representsRawStrikesPenaltiesAdjustedAutomaticLossOutcomeAndWinner() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        BattleResult result = BattleResult.finalise(
                UUID.randomUUID(),
                UUID.randomUUID(),
                T0,
                "scoring-v1",
                a,
                b,
                80,
                70,
                3,
                1);

        assertEquals(80, result.accountARawScore());
        assertEquals(70, result.accountBRawScore());
        assertEquals(3, result.accountAStrikeTotal());
        assertEquals(1, result.accountBStrikeTotal());
        assertEquals(10, result.accountAPenaltyPoints());
        assertEquals(0, result.accountBPenaltyPoints());
        assertEquals(70, result.accountAAdjustedScore());
        assertEquals(70, result.accountBAdjustedScore());
        assertFalse(result.accountAAutomaticLoss());
        assertFalse(result.accountBAutomaticLoss());
        assertEquals(BattleResult.Outcome.DRAW, result.outcomeEnum());
        assertNull(result.winner());
    }

    @Test
    void fiveStrikesCauseAutomaticLossRegardlessOfScore() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        BattleResult result = BattleResult.finalise(
                UUID.randomUUID(),
                UUID.randomUUID(),
                T0,
                "scoring-v1",
                a,
                b,
                95,
                40,
                5,
                0);

        assertTrue(result.accountAAutomaticLoss());
        assertFalse(result.accountBAutomaticLoss());
        assertEquals(BattleResult.Outcome.ACCOUNT_B_WIN, result.outcomeEnum());
        assertEquals(b, result.winner());
    }

    @Test
    void doubleDisqualificationWhenBothHaveFiveOrMoreStrikes() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        BattleResult result = BattleResult.finalise(
                UUID.randomUUID(),
                UUID.randomUUID(),
                T0,
                "scoring-v1",
                a,
                b,
                90,
                90,
                5,
                6);

        assertTrue(result.doubleDisqualification());
        assertEquals(BattleResult.Outcome.DOUBLE_DISQUALIFICATION, result.outcomeEnum());
        assertNull(result.winner());
    }

    @Test
    void higherAdjustedScoreWinsWhenNoAutomaticLoss() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        BattleResult result = BattleResult.finalise(
                UUID.randomUUID(),
                UUID.randomUUID(),
                T0,
                "scoring-v1",
                a,
                b,
                72,
                60,
                0,
                0);
        assertEquals(BattleResult.Outcome.ACCOUNT_A_WIN, result.outcomeEnum());
        assertEquals(a, result.winner());
    }

    @Test
    void rejectsInconsistentAdjustedScoresOrWinner() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new BattleResult(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "ACCOUNT_A_WIN",
                        T0,
                        "scoring-v1",
                        (short) 80,
                        (short) 70,
                        (short) 0,
                        (short) 0,
                        (short) 0,
                        (short) 0,
                        (short) 79, // wrong adjusted
                        (short) 70,
                        UUID.randomUUID()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new BattleResult(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "DRAW",
                        T0,
                        "scoring-v1",
                        (short) 50,
                        (short) 50,
                        (short) 0,
                        (short) 0,
                        (short) 0,
                        (short) 0,
                        (short) 50,
                        (short) 50,
                        UUID.randomUUID())); // winner not allowed
    }
}
