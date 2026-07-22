package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.WaitingFairnessBonus;
import com.minduel.matchmaking.application.WaitingFairnessBonus.WaitBand;
import com.minduel.matchmaking.config.CompatibilityThresholdConfiguration;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Waiting fairness and soft pair-score thresholds (KB §11.4): band boundaries and monotonicity.
 */
final class WaitingFairnessBonusTest {

    @Test
    void thresholdBoundariesAt89_90_179_180() {
        assertEquals(WaitBand.ZERO_TO_89, WaitingFairnessBonus.bandForSeconds(0));
        assertEquals(WaitBand.ZERO_TO_89, WaitingFairnessBonus.bandForSeconds(89));
        assertEquals(WaitBand.NINETY_TO_179, WaitingFairnessBonus.bandForSeconds(90));
        assertEquals(WaitBand.NINETY_TO_179, WaitingFairnessBonus.bandForSeconds(179));
        assertEquals(WaitBand.ONE_EIGHTY_PLUS, WaitingFairnessBonus.bandForSeconds(180));

        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(89))
                        .compareTo(new BigDecimal("0.62")));
        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(90))
                        .compareTo(new BigDecimal("0.55")));
        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(179))
                        .compareTo(new BigDecimal("0.55")));
        assertEquals(
                0,
                WaitingFairnessBonus.minimumPairScoreForWait(Duration.ofSeconds(180))
                        .compareTo(new BigDecimal("0.48")));
    }

    @Test
    void initialAndFullyRelaxedThresholdsMatchVersionedConfiguration() {
        CompatibilityThresholdConfiguration config = CompatibilityThresholdConfiguration.initialDefaults();
        assertEquals(0, WaitingFairnessBonus.MIN_PAIR_SCORE_BAND1.compareTo(config.initialMinPairScore()));
        assertEquals(0, WaitingFairnessBonus.MIN_PAIR_SCORE_BAND3.compareTo(config.minimumAfterWaitRelaxation()));
    }

    @Test
    void bonusIsMonotonicAcrossAllBands() {
        BigDecimal previous = WaitingFairnessBonus.bonusForWaitSeconds(0);
        assertEquals(0, previous.compareTo(new BigDecimal("0.000000")));
        for (long seconds = 1; seconds <= 400; seconds++) {
            BigDecimal next = WaitingFairnessBonus.bonusForWaitSeconds(seconds);
            assertTrue(
                    next.compareTo(previous) >= 0,
                    () -> "non-monotonic at t=" + seconds + " prev=" + previous + " next=" + next);
            previous = next;
        }
        assertEquals(0, WaitingFairnessBonus.bonusForWaitSeconds(360).compareTo(new BigDecimal("1.000000")));
    }

    @Test
    void bonusBoundaryValuesIncreaseAcrossBands() {
        BigDecimal at0 = WaitingFairnessBonus.bonusForWaitSeconds(0);
        BigDecimal at89 = WaitingFairnessBonus.bonusForWaitSeconds(89);
        BigDecimal at90 = WaitingFairnessBonus.bonusForWaitSeconds(90);
        BigDecimal at179 = WaitingFairnessBonus.bonusForWaitSeconds(179);
        BigDecimal at180 = WaitingFairnessBonus.bonusForWaitSeconds(180);
        assertTrue(at89.compareTo(at0) >= 0);
        assertTrue(at90.compareTo(at89) >= 0);
        assertTrue(at179.compareTo(at90) >= 0);
        assertTrue(at180.compareTo(at179) >= 0);
    }

    @Test
    void pairBonusUsesLongerWaitAtBoundaries() {
        BigDecimal pair = WaitingFairnessBonus.bonusForPair(Duration.ofSeconds(10), Duration.ofSeconds(180));
        assertEquals(0, pair.compareTo(WaitingFairnessBonus.bonusForWaitSeconds(180)));
        assertTrue(pair.compareTo(WaitingFairnessBonus.bonusForWaitSeconds(10)) > 0);
    }

    @Test
    void softThresholdBoundaryAcceptance() {
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(new BigDecimal("0.62"), Duration.ofSeconds(0)));
        assertFalse(WaitingFairnessBonus.meetsSoftThreshold(new BigDecimal("0.619"), Duration.ofSeconds(0)));
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(new BigDecimal("0.48"), Duration.ofSeconds(180)));
        assertFalse(WaitingFairnessBonus.meetsSoftThreshold(new BigDecimal("0.479"), Duration.ofSeconds(180)));
    }

    @Test
    void rejectsNegativeWait() {
        assertThrows(IllegalArgumentException.class, () -> WaitingFairnessBonus.bonusForWaitSeconds(-1));
    }
}
