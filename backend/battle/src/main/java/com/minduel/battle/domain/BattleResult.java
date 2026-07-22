package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable finalised battle outcome (KB FR-030–FR-033 / D-013–D-014).
 *
 * <p>Holds raw scores, strike totals, penalties, adjusted scores, automatic-loss flags (derived),
 * outcome and optional winner. Strike totals are part of the <b>result</b> record only — never an
 * active-battle projection.
 */
public record BattleResult(
        UUID id,
        UUID battleId,
        String outcome,
        Instant finalisedAt,
        String ruleVersion,
        short accountARaw,
        short accountBRaw,
        short accountAStrikes,
        short accountBStrikes,
        short accountAPenalty,
        short accountBPenalty,
        short accountAAdjusted,
        short accountBAdjusted,
        UUID winnerAccountId) {

    public enum Outcome {
        ACCOUNT_A_WIN,
        ACCOUNT_B_WIN,
        DRAW,
        NO_CONTEST,
        /** Both participants have five or more strikes (FR-032). */
        DOUBLE_DISQUALIFICATION
    }

    private static final Set<String> OUTCOMES = Set.of(
            "ACCOUNT_A_WIN",
            "ACCOUNT_B_WIN",
            "DRAW",
            "NO_CONTEST",
            "DOUBLE_DISQUALIFICATION");

    public static final int MAX_RAW = 100; // ten rounds × 10
    public static final int MAX_STRIKES = 10;

    public BattleResult {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(finalisedAt, "finalisedAt");
        Objects.requireNonNull(ruleVersion, "ruleVersion");
        outcome = outcome.strip().toUpperCase(java.util.Locale.ROOT);
        if (!OUTCOMES.contains(outcome)) {
            throw new IllegalArgumentException("unsupported outcome");
        }
        if (ruleVersion.isBlank() || ruleVersion.length() > 40) {
            throw new IllegalArgumentException("ruleVersion must contain 1..40 characters");
        }
        validateRange(accountARaw, 0, MAX_RAW, "accountARaw");
        validateRange(accountBRaw, 0, MAX_RAW, "accountBRaw");
        validateRange(accountAStrikes, 0, MAX_STRIKES, "accountAStrikes");
        validateRange(accountBStrikes, 0, MAX_STRIKES, "accountBStrikes");
        if ((accountAPenalty != 0 && accountAPenalty != Strike.PENALTY_POINTS)
                || (accountBPenalty != 0 && accountBPenalty != Strike.PENALTY_POINTS)) {
            throw new IllegalArgumentException("penalties must be 0 or " + Strike.PENALTY_POINTS);
        }
        if (accountAAdjusted != Math.max(0, accountARaw - accountAPenalty)
                || accountBAdjusted != Math.max(0, accountBRaw - accountBPenalty)) {
            throw new IllegalArgumentException("adjusted scores must apply penalties");
        }
        boolean winnerRequired =
                outcome.equals("ACCOUNT_A_WIN") || outcome.equals("ACCOUNT_B_WIN");
        if (winnerRequired != (winnerAccountId != null)) {
            throw new IllegalArgumentException("winner must agree with outcome");
        }
        if (outcome.equals("DOUBLE_DISQUALIFICATION") && winnerAccountId != null) {
            throw new IllegalArgumentException("double disqualification has no winner");
        }
    }

    /**
     * Builds a result from raw totals and strike counts using KB penalty / automatic-loss rules.
     */
    public static BattleResult finalise(
            UUID id,
            UUID battleId,
            Instant finalisedAt,
            String ruleVersion,
            UUID accountAId,
            UUID accountBId,
            int accountARaw,
            int accountBRaw,
            int accountAStrikes,
            int accountBStrikes) {
        Objects.requireNonNull(accountAId, "accountAId");
        Objects.requireNonNull(accountBId, "accountBId");
        short aPen = (short) Strike.penaltyPointsFor(accountAStrikes);
        short bPen = (short) Strike.penaltyPointsFor(accountBStrikes);
        short aAdj = (short) Math.max(0, accountARaw - aPen);
        short bAdj = (short) Math.max(0, accountBRaw - bPen);
        boolean aAuto = Strike.causesAutomaticLoss(accountAStrikes);
        boolean bAuto = Strike.causesAutomaticLoss(accountBStrikes);

        String outcome;
        UUID winner;
        if (aAuto && bAuto) {
            outcome = Outcome.DOUBLE_DISQUALIFICATION.name();
            winner = null;
        } else if (aAuto) {
            outcome = Outcome.ACCOUNT_B_WIN.name();
            winner = accountBId;
        } else if (bAuto) {
            outcome = Outcome.ACCOUNT_A_WIN.name();
            winner = accountAId;
        } else if (aAdj > bAdj) {
            outcome = Outcome.ACCOUNT_A_WIN.name();
            winner = accountAId;
        } else if (bAdj > aAdj) {
            outcome = Outcome.ACCOUNT_B_WIN.name();
            winner = accountBId;
        } else {
            outcome = Outcome.DRAW.name();
            winner = null;
        }

        return new BattleResult(
                id,
                battleId,
                outcome,
                finalisedAt,
                ruleVersion,
                (short) accountARaw,
                (short) accountBRaw,
                (short) accountAStrikes,
                (short) accountBStrikes,
                aPen,
                bPen,
                aAdj,
                bAdj,
                winner);
    }

    public Outcome outcomeEnum() {
        return Outcome.valueOf(outcome);
    }

    public boolean accountAAutomaticLoss() {
        return Strike.causesAutomaticLoss(accountAStrikes);
    }

    public boolean accountBAutomaticLoss() {
        return Strike.causesAutomaticLoss(accountBStrikes);
    }

    public boolean doubleDisqualification() {
        return accountAAutomaticLoss() && accountBAutomaticLoss();
    }

    public int accountARawScore() {
        return accountARaw;
    }

    public int accountBRawScore() {
        return accountBRaw;
    }

    public int accountAStrikeTotal() {
        return accountAStrikes;
    }

    public int accountBStrikeTotal() {
        return accountBStrikes;
    }

    public int accountAPenaltyPoints() {
        return accountAPenalty;
    }

    public int accountBPenaltyPoints() {
        return accountBPenalty;
    }

    public int accountAAdjustedScore() {
        return accountAAdjusted;
    }

    public int accountBAdjustedScore() {
        return accountBAdjusted;
    }

    public UUID winner() {
        return winnerAccountId;
    }

    private static void validateRange(short value, int minimum, int maximum, String field) {
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(field + " is outside its permitted range");
        }
    }
}
