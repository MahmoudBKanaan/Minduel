package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.minduel.battle.application.BattleResultCalculator;
import com.minduel.battle.application.BattleResultCalculator.CalculationInput;
import com.minduel.battle.application.BattleResultCalculator.CalculationResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Ticket 1315: exhaustive nested matrix of strike totals 0..10 for both seats and raw totals
 * {0, 10, 50, 90, 100}, compared against an independent reference implementation (KB FR-030–FR-033 /
 * D-013–D-014). Does not call production finalisation helpers inside the reference.
 */
@DisplayName("1315 strike total × raw score outcome matrix")
final class StrikeTotalOutcomeMatrixTest {
    private static final Instant T0 = Instant.parse("2026-07-23T12:00:00Z");
    private static final String RULE = "scoring-v1";
    private static final UUID ACCOUNT_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ACCOUNT_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final int[] STRIKES = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
    private static final int[] RAWS = {0, 10, 50, 90, 100};

    private final BattleResultCalculator calculator = new BattleResultCalculator();

    @ParameterizedTest(name = "{0}")
    @MethodSource("matrixCases")
    void productionMatchesIndependentReference(
            int strikesA, int strikesB, int rawA, int rawB, IndependentOutcome expected) {
        UUID battleId = UUID.randomUUID();
        UUID resultId = UUID.randomUUID();

        BattleResult domain = BattleResult.finalise(
                resultId,
                battleId,
                T0,
                RULE,
                ACCOUNT_A,
                ACCOUNT_B,
                rawA,
                rawB,
                strikesA,
                strikesB);

        assertEquals(expected.outcome().name(), domain.outcome());
        assertEquals(expected.penaltyA(), domain.accountAPenalty());
        assertEquals(expected.penaltyB(), domain.accountBPenalty());
        assertEquals(expected.adjustedA(), domain.accountAAdjusted());
        assertEquals(expected.adjustedB(), domain.accountBAdjusted());
        assertEquals(expected.automaticLossA(), domain.accountAAutomaticLoss());
        assertEquals(expected.automaticLossB(), domain.accountBAutomaticLoss());
        assertEquals(expected.winnerAccountId(), domain.winnerAccountId());
        assertEquals(strikesA, domain.accountAStrikes());
        assertEquals(strikesB, domain.accountBStrikes());
        assertEquals(rawA, domain.accountARaw());
        assertEquals(rawB, domain.accountBRaw());

        CalculationResult calc = calculator.calculate(new CalculationInput(
                battleId,
                ACCOUNT_A,
                ACCOUNT_B,
                tenScoresSummingTo(rawA),
                tenScoresSummingTo(rawB),
                strikesA,
                strikesB,
                T0,
                RULE));

        assertEquals(expected.outcome(), calc.outcome());
        assertEquals(expected.winnerAccountId(), calc.winnerAccountId());
        assertEquals(expected.penaltyA(), calc.seatA().penalty());
        assertEquals(expected.penaltyB(), calc.seatB().penalty());
        assertEquals(expected.adjustedA(), calc.seatA().adjustedScore());
        assertEquals(expected.adjustedB(), calc.seatB().adjustedScore());
        assertEquals(expected.automaticLossA(), calc.seatA().automaticLoss());
        assertEquals(expected.automaticLossB(), calc.seatB().automaticLoss());
        assertEquals(rawA, calc.seatA().rawScore());
        assertEquals(rawB, calc.seatB().rawScore());
        assertEquals(expected.outcome().name(), calc.battleResult().outcome());

        // Priority helper must agree with the same independent rules
        assertEquals(
                expected.outcome(),
                BattleResultCalculator.resolveOutcomePriority(
                        expected.automaticLossA(),
                        expected.automaticLossB(),
                        expected.adjustedA(),
                        expected.adjustedB()));

        if (expected.outcome() == BattleResult.Outcome.DOUBLE_DISQUALIFICATION) {
            assertNull(domain.winnerAccountId());
            assertNull(calc.winnerAccountId());
        }
    }

    static Stream<Arguments> matrixCases() {
        List<Arguments> cases = new ArrayList<>(STRIKES.length * STRIKES.length * RAWS.length * RAWS.length);
        for (int strikesA : STRIKES) {
            for (int strikesB : STRIKES) {
                for (int rawA : RAWS) {
                    for (int rawB : RAWS) {
                        IndependentOutcome expected =
                                IndependentBattleResultReference.compute(rawA, rawB, strikesA, strikesB);
                        String name = "sA=" + strikesA + ",sB=" + strikesB
                                + ",rA=" + rawA + ",rB=" + rawB
                                + "→" + expected.outcome();
                        cases.add(Arguments.of(
                                Named.of(name, strikesA),
                                strikesB,
                                rawA,
                                rawB,
                                expected));
                    }
                }
            }
        }
        return cases.stream();
    }

    /**
     * Independent reference: reimplements KB penalty / auto-loss / outcome priority without
     * calling {@link BattleResult#finalise} or {@link BattleResultCalculator}.
     */
    static final class IndependentBattleResultReference {
        private static final int PENALTY_THRESHOLD = 3;
        private static final int AUTO_LOSS_THRESHOLD = 5;
        private static final int PENALTY_POINTS = 10;

        private IndependentBattleResultReference() {}

        static IndependentOutcome compute(int rawA, int rawB, int strikesA, int strikesB) {
            int penaltyA = strikesA >= PENALTY_THRESHOLD ? PENALTY_POINTS : 0;
            int penaltyB = strikesB >= PENALTY_THRESHOLD ? PENALTY_POINTS : 0;
            int adjustedA = Math.max(0, rawA - penaltyA);
            int adjustedB = Math.max(0, rawB - penaltyB);
            boolean autoA = strikesA >= AUTO_LOSS_THRESHOLD;
            boolean autoB = strikesB >= AUTO_LOSS_THRESHOLD;

            BattleResult.Outcome outcome;
            UUID winner;
            if (autoA && autoB) {
                outcome = BattleResult.Outcome.DOUBLE_DISQUALIFICATION;
                winner = null;
            } else if (autoA) {
                outcome = BattleResult.Outcome.ACCOUNT_B_WIN;
                winner = ACCOUNT_B;
            } else if (autoB) {
                outcome = BattleResult.Outcome.ACCOUNT_A_WIN;
                winner = ACCOUNT_A;
            } else if (adjustedA > adjustedB) {
                outcome = BattleResult.Outcome.ACCOUNT_A_WIN;
                winner = ACCOUNT_A;
            } else if (adjustedB > adjustedA) {
                outcome = BattleResult.Outcome.ACCOUNT_B_WIN;
                winner = ACCOUNT_B;
            } else {
                outcome = BattleResult.Outcome.DRAW;
                winner = null;
            }
            return new IndependentOutcome(
                    outcome, penaltyA, penaltyB, adjustedA, adjustedB, autoA, autoB, winner);
        }
    }

    record IndependentOutcome(
            BattleResult.Outcome outcome,
            int penaltyA,
            int penaltyB,
            int adjustedA,
            int adjustedB,
            boolean automaticLossA,
            boolean automaticLossB,
            UUID winnerAccountId) {}

    /** Distributes a 0..100 raw total into ten integer scores of 0..10 (matrix raws are multiples of 10). */
    private static List<Integer> tenScoresSummingTo(int raw) {
        if (raw < 0 || raw > 100) {
            throw new IllegalArgumentException("raw out of range");
        }
        int base = raw / 10;
        int rem = raw % 10;
        List<Integer> scores = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            int extra = i < rem ? 1 : 0;
            scores.add(base + extra);
        }
        return List.copyOf(scores);
    }
}
