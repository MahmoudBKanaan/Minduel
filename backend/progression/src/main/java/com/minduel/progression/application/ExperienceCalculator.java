package com.minduel.progression.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Winner-only experience gain (KB FR-035 / BR-031 / D-015 / §14.6).
 *
 * <p>{@code ExperienceGain = AdjustedScore(winner) × 0.01} exactly. Loser, tie, cancellation,
 * forfeit and double disqualification receive zero.
 */
@Component
public final class ExperienceCalculator {
    public static final int MAX_ADJUSTED_SCORE = 100;
    public static final BigDecimal GAIN_FACTOR = new BigDecimal("0.01");
    public static final BigDecimal ZERO = new BigDecimal("0.00");

    /** Eligibility / outcome classes that drive whether a gain is awarded. */
    public enum OutcomeClass {
        /** Ordinary or automatic-loss numeric winner. */
        WINNER,
        LOSER,
        TIE,
        CANCELLATION,
        FORFEIT,
        DOUBLE_DISQUALIFICATION
    }

    public ExperienceCalculator() {}

    /**
     * Computes the experience gain for a battle outcome.
     *
     * @param outcomeClass who this calculation is for relative to the result
     * @param winnerAdjustedScore winner's adjusted score 0..100; ignored when outcome is not
     *     {@link OutcomeClass#WINNER}
     * @return scale-2 amount in {@code 0.00..1.00}
     */
    public BigDecimal calculate(OutcomeClass outcomeClass, int winnerAdjustedScore) {
        Objects.requireNonNull(outcomeClass, "outcomeClass");
        if (outcomeClass != OutcomeClass.WINNER) {
            return ZERO;
        }
        if (winnerAdjustedScore < 0 || winnerAdjustedScore > MAX_ADJUSTED_SCORE) {
            throw new IllegalArgumentException("winner adjusted score must be 0..100");
        }
        return BigDecimal.valueOf(winnerAdjustedScore)
                .multiply(GAIN_FACTOR)
                .setScale(2, RoundingMode.UNNECESSARY);
    }

    /**
     * Convenience for battle-result enums that already know whether the account won.
     *
     * @param isWinner true only for an ordinary or automatic-loss winner
     * @param doubleDisqualification both seats automatic-loss
     * @param tie equal adjusted without auto-loss
     * @param cancelled cancelled / no-contest
     * @param forfeited forfeit termination
     * @param winnerAdjustedScore adjusted score of the winner when {@code isWinner}
     */
    public BigDecimal calculateForResult(
            boolean isWinner,
            boolean doubleDisqualification,
            boolean tie,
            boolean cancelled,
            boolean forfeited,
            int winnerAdjustedScore) {
        if (doubleDisqualification) {
            return calculate(OutcomeClass.DOUBLE_DISQUALIFICATION, winnerAdjustedScore);
        }
        if (cancelled) {
            return calculate(OutcomeClass.CANCELLATION, winnerAdjustedScore);
        }
        if (forfeited) {
            return calculate(OutcomeClass.FORFEIT, winnerAdjustedScore);
        }
        if (tie) {
            return calculate(OutcomeClass.TIE, winnerAdjustedScore);
        }
        if (isWinner) {
            return calculate(OutcomeClass.WINNER, winnerAdjustedScore);
        }
        return calculate(OutcomeClass.LOSER, winnerAdjustedScore);
    }
}
