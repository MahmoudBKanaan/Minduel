package com.minduel.battle.application.port;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Awards winner progression for a finalised battle (KB FR progression / BR-043). Invoked only from
 * the battle finalisation transaction.
 */
public interface ProgressionAwardPort {
    record ProgressionSnapshot(
            UUID accountId,
            BigDecimal previousTotal,
            BigDecimal amountAwarded,
            BigDecimal newTotal,
            String titleBand,
            boolean awarded) {}

    /**
     * Idempotent award for the battle winner. Losers/ties/DQ receive zero experience.
     *
     * @return snapshot for the winner (or empty award for non-winners when requested)
     */
    ProgressionSnapshot awardIfWinner(
            UUID battleId, UUID accountId, boolean isWinner, String progressionRuleVersion);
}
