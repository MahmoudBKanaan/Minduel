package com.minduel.battle.application;

import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.Strike;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Authoritative battle result calculation (KB FR-030–FR-033 / D-013–D-014).
 *
 * <ol>
 *   <li>Sum ten received peer scores per seat (raw 0..100)
 *   <li>Apply one 10-point penalty when strikes ≥ 3
 *   <li>Clamp adjusted score ≥ 0
 *   <li>Automatic loss when strikes ≥ 5
 *   <li>Outcome priority: double DQ → single auto-loss → higher adjusted → draw
 * </ol>
 */
@Component
public final class BattleResultCalculator {
    public static final int ROUNDS = 10;
    public static final int MAX_PER_ROUND = 10;
    public static final int MAX_RAW = ROUNDS * MAX_PER_ROUND;
    public static final int PENALTY_THRESHOLD = Strike.PENALTY_THRESHOLD;
    public static final int AUTOMATIC_LOSS_THRESHOLD = Strike.AUTOMATIC_LOSS_THRESHOLD;
    public static final int PENALTY_POINTS = Strike.PENALTY_POINTS;

    public record SeatTotals(int rawScore, int strikes, int penalty, int adjustedScore, boolean automaticLoss) {
        public SeatTotals {
            if (rawScore < 0 || rawScore > MAX_RAW) {
                throw new IllegalArgumentException("rawScore out of range");
            }
            if (strikes < 0 || strikes > 10) {
                throw new IllegalArgumentException("strikes out of range");
            }
            if (penalty != 0 && penalty != PENALTY_POINTS) {
                throw new IllegalArgumentException("penalty must be 0 or 10");
            }
            if (adjustedScore != Math.max(0, rawScore - penalty)) {
                throw new IllegalArgumentException("adjustedScore inconsistent");
            }
            if (automaticLoss != (strikes >= AUTOMATIC_LOSS_THRESHOLD)) {
                throw new IllegalArgumentException("automaticLoss inconsistent with strikes");
            }
        }
    }

    public record CalculationInput(
            UUID battleId,
            UUID accountAId,
            UUID accountBId,
            List<Integer> receivedScoresSeatA,
            List<Integer> receivedScoresSeatB,
            int strikesSeatA,
            int strikesSeatB,
            Instant finalisedAt,
            String ruleVersion) {
        public CalculationInput {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
            receivedScoresSeatA = List.copyOf(Objects.requireNonNull(receivedScoresSeatA, "scoresA"));
            receivedScoresSeatB = List.copyOf(Objects.requireNonNull(receivedScoresSeatB, "scoresB"));
            Objects.requireNonNull(finalisedAt, "finalisedAt");
            Objects.requireNonNull(ruleVersion, "ruleVersion");
            if (receivedScoresSeatA.size() != ROUNDS || receivedScoresSeatB.size() != ROUNDS) {
                throw new IllegalArgumentException("exactly ten received scores required per seat");
            }
            for (int s : receivedScoresSeatA) {
                if (s < 0 || s > MAX_PER_ROUND) {
                    throw new IllegalArgumentException("seat A score out of range");
                }
            }
            for (int s : receivedScoresSeatB) {
                if (s < 0 || s > MAX_PER_ROUND) {
                    throw new IllegalArgumentException("seat B score out of range");
                }
            }
        }
    }

    public record CalculationResult(
            BattleResult battleResult,
            SeatTotals seatA,
            SeatTotals seatB,
            BattleResult.Outcome outcome,
            UUID winnerAccountId) {}

    public BattleResultCalculator() {}

    public CalculationResult calculate(CalculationInput input) {
        Objects.requireNonNull(input, "input");
        int rawA = sum(input.receivedScoresSeatA());
        int rawB = sum(input.receivedScoresSeatB());
        SeatTotals a = totals(rawA, input.strikesSeatA());
        SeatTotals b = totals(rawB, input.strikesSeatB());

        BattleResult result = BattleResult.finalise(
                UUID.randomUUID(),
                input.battleId(),
                input.finalisedAt(),
                input.ruleVersion(),
                input.accountAId(),
                input.accountBId(),
                rawA,
                rawB,
                input.strikesSeatA(),
                input.strikesSeatB());

        // Outcome priority already encoded in BattleResult.finalise
        return new CalculationResult(
                result, a, b, result.outcomeEnum(), result.winnerAccountId());
    }

    public static SeatTotals totals(int rawScore, int strikes) {
        int penalty = Strike.penaltyPointsFor(strikes);
        int adjusted = Math.max(0, rawScore - penalty);
        boolean autoLoss = Strike.causesAutomaticLoss(strikes);
        return new SeatTotals(rawScore, strikes, penalty, adjusted, autoLoss);
    }

    public static int sum(List<Integer> tenScores) {
        Objects.requireNonNull(tenScores, "tenScores");
        if (tenScores.size() != ROUNDS) {
            throw new IllegalArgumentException("exactly ten scores required");
        }
        int total = 0;
        for (int s : tenScores) {
            if (s < 0 || s > MAX_PER_ROUND) {
                throw new IllegalArgumentException("score must be 0..10");
            }
            total += s;
        }
        return total;
    }

    /**
     * Outcome priority (documented for tests):
     *
     * <ol>
     *   <li>Both automatic loss → DOUBLE_DISQUALIFICATION
     *   <li>Only A auto-loss → B wins
     *   <li>Only B auto-loss → A wins
     *   <li>Higher adjusted score wins
     *   <li>Equal adjusted → DRAW
     * </ol>
     */
    public static BattleResult.Outcome resolveOutcomePriority(
            boolean aAutoLoss, boolean bAutoLoss, int adjustedA, int adjustedB) {
        if (aAutoLoss && bAutoLoss) {
            return BattleResult.Outcome.DOUBLE_DISQUALIFICATION;
        }
        if (aAutoLoss) {
            return BattleResult.Outcome.ACCOUNT_B_WIN;
        }
        if (bAutoLoss) {
            return BattleResult.Outcome.ACCOUNT_A_WIN;
        }
        if (adjustedA > adjustedB) {
            return BattleResult.Outcome.ACCOUNT_A_WIN;
        }
        if (adjustedB > adjustedA) {
            return BattleResult.Outcome.ACCOUNT_B_WIN;
        }
        return BattleResult.Outcome.DRAW;
    }
}
