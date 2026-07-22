package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleResultCalculator.CalculationInput;
import com.minduel.battle.application.BattleResultCalculator.CalculationResult;
import com.minduel.battle.application.BattleResultCalculator.SeatTotals;
import com.minduel.battle.domain.BattleResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BattleResultCalculatorTest {
    private static final Instant T0 = Instant.parse("2026-07-22T20:00:00Z");
    private final BattleResultCalculator calculator = new BattleResultCalculator();

    @Test
    void sumsTenReceivedScores() {
        List<Integer> tens = ten(8);
        assertEquals(80, BattleResultCalculator.sum(tens));
        assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.sum(List.of(1, 2)));
    }

    @Test
    void appliesOneTenPointPenaltyAtThreeStrikesAndClampsAtZero() {
        SeatTotals withPenalty = BattleResultCalculator.totals(25, 3);
        assertEquals(10, withPenalty.penalty());
        assertEquals(15, withPenalty.adjustedScore());
        assertFalse(withPenalty.automaticLoss());

        SeatTotals clamped = BattleResultCalculator.totals(5, 3);
        assertEquals(0, clamped.adjustedScore());

        SeatTotals noPenalty = BattleResultCalculator.totals(40, 2);
        assertEquals(0, noPenalty.penalty());
        assertEquals(40, noPenalty.adjustedScore());
    }

    @Test
    void automaticLossAtFiveStrikesAndOutcomePriority() {
        assertEquals(
                BattleResult.Outcome.DOUBLE_DISQUALIFICATION,
                BattleResultCalculator.resolveOutcomePriority(true, true, 90, 90));
        assertEquals(
                BattleResult.Outcome.ACCOUNT_B_WIN,
                BattleResultCalculator.resolveOutcomePriority(true, false, 99, 10));
        assertEquals(
                BattleResult.Outcome.ACCOUNT_A_WIN,
                BattleResultCalculator.resolveOutcomePriority(false, true, 10, 99));
        assertEquals(
                BattleResult.Outcome.ACCOUNT_A_WIN,
                BattleResultCalculator.resolveOutcomePriority(false, false, 70, 60));
        assertEquals(
                BattleResult.Outcome.DRAW,
                BattleResultCalculator.resolveOutcomePriority(false, false, 50, 50));
    }

    @Test
    void calculateAppliesFullPipeline() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        CalculationResult result = calculator.calculate(new CalculationInput(
                UUID.randomUUID(),
                a,
                b,
                ten(9),
                ten(8),
                3,
                0,
                T0,
                "scoring-v1"));

        assertEquals(90, result.seatA().rawScore());
        assertEquals(80, result.seatB().rawScore());
        assertEquals(10, result.seatA().penalty());
        assertEquals(80, result.seatA().adjustedScore());
        assertEquals(80, result.seatB().adjustedScore());
        assertEquals(BattleResult.Outcome.DRAW, result.outcome());
        assertNull(result.winnerAccountId());
    }

    @Test
    void fiveStrikesOverrideHigherRawScore() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        CalculationResult result = calculator.calculate(new CalculationInput(
                UUID.randomUUID(),
                a,
                b,
                ten(10),
                ten(1),
                5,
                0,
                T0,
                "scoring-v1"));
        assertTrue(result.seatA().automaticLoss());
        assertEquals(BattleResult.Outcome.ACCOUNT_B_WIN, result.outcome());
        assertEquals(b, result.winnerAccountId());
    }

    private static List<Integer> ten(int score) {
        List<Integer> list = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            list.add(score);
        }
        return list;
    }
}
