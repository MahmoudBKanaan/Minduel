package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.WaitingFairnessBonus.WaitBand;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

final class WaitingFairnessBonusTest {

    @Test
    void bandsMatchKnowledgeBaseThresholds() {
        assertEquals(WaitBand.ZERO_TO_89, WaitingFairnessBonus.bandForSeconds(0));
        assertEquals(WaitBand.ZERO_TO_89, WaitingFairnessBonus.bandForSeconds(89));
        assertEquals(WaitBand.NINETY_TO_179, WaitingFairnessBonus.bandForSeconds(90));
        assertEquals(WaitBand.NINETY_TO_179, WaitingFairnessBonus.bandForSeconds(179));
        assertEquals(WaitBand.ONE_EIGHTY_PLUS, WaitingFairnessBonus.bandForSeconds(180));
        assertEquals(WaitBand.ONE_EIGHTY_PLUS, WaitingFairnessBonus.bandForSeconds(10_000));
    }

    @Test
    void minimumPairScoresMatchKbTable() {
        assertEquals(0, WaitingFairnessBonus.MIN_PAIR_SCORE_BAND1.compareTo(bd("0.62")));
        assertEquals(0, WaitingFairnessBonus.MIN_PAIR_SCORE_BAND2.compareTo(bd("0.55")));
        assertEquals(0, WaitingFairnessBonus.MIN_PAIR_SCORE_BAND3.compareTo(bd("0.48")));
        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(45))
                        .compareTo(bd("0.62")));
        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(120))
                        .compareTo(bd("0.55")));
        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(200))
                        .compareTo(bd("0.48")));
    }

    @Test
    void bonusIsMonotonicWithWaitTime() {
        BigDecimal prev = WaitingFairnessBonus.bonusForWaitSeconds(0);
        for (long s = 1; s <= 400; s++) {
            BigDecimal next = WaitingFairnessBonus.bonusForWaitSeconds(s);
            assertTrue(
                    next.compareTo(prev) >= 0,
                    () -> "bonus decreased between waits: " + prev + " -> " + next);
            prev = next;
        }
        assertEquals(0, WaitingFairnessBonus.bonusForWaitSeconds(0).compareTo(bd("0.000000")));
        assertEquals(0, WaitingFairnessBonus.bonusForWaitSeconds(360).compareTo(bd("1.000000")));
    }

    @Test
    void pairBonusUsesLongerWaitingParticipant() {
        BigDecimal shortLong = WaitingFairnessBonus.bonusForPair(
                Duration.ofSeconds(10), Duration.ofSeconds(200));
        BigDecimal longShort = WaitingFairnessBonus.bonusForPair(
                Duration.ofSeconds(200), Duration.ofSeconds(10));
        BigDecimal onlyLong = WaitingFairnessBonus.bonusForWait(Duration.ofSeconds(200));
        assertEquals(0, shortLong.compareTo(longShort));
        assertEquals(0, shortLong.compareTo(onlyLong));
        assertTrue(shortLong.compareTo(WaitingFairnessBonus.bonusForWait(Duration.ofSeconds(10))) > 0);
    }

    @Test
    void softThresholdDoesNotClaimHardFilterOverride() {
        // Documentation contract: meetsSoftThreshold only compares scores — hard filters separate.
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(bd("0.62"), Duration.ofSeconds(30)));
        assertFalse(WaitingFairnessBonus.meetsSoftThreshold(bd("0.61"), Duration.ofSeconds(30)));
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(bd("0.48"), Duration.ofSeconds(180)));
        assertFalse(WaitingFairnessBonus.meetsSoftThreshold(bd("0.47"), Duration.ofSeconds(180)));
    }

    @Test
    void rejectsNegativeWait() {
        assertThrows(
                IllegalArgumentException.class,
                () -> WaitingFairnessBonus.bonusForWait(Duration.ofSeconds(-1)));
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
