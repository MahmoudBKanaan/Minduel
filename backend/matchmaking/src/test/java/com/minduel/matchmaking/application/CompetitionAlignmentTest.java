package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CompetitionAlignment.AlignmentResult;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class CompetitionAlignmentTest {

    @Test
    void identicalCentroidAndCompetitionYieldUnitAlignment() {
        BigDecimal[] ones = filled(BigDecimal.ONE);
        PairCentroid centroid = PairCentroidCalculator.compute(
                ones, ones, filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        AlignmentResult result = CompetitionAlignment.align(centroid, ones);
        assertTrue(result.available());
        assertEquals(0, result.cosine().compareTo(bd("1.000000")));
        assertEquals(0, result.unitIntervalScore().compareTo(bd("1.000000")));
    }

    @Test
    void oppositeVectorsYieldZeroUnitScore() {
        BigDecimal[] a = filled(BigDecimal.ONE);
        BigDecimal[] b = filled(BigDecimal.ONE);
        PairCentroid centroid = PairCentroidCalculator.compute(
                a, b, filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        AlignmentResult result = CompetitionAlignment.align(centroid, filled(BigDecimal.ONE.negate()));
        assertTrue(result.available());
        assertEquals(0, result.unitIntervalScore().compareTo(bd("0.000000")));
    }

    @Test
    void halvesDimensionContributionWhenEitherConfidenceBelow035() {
        BigDecimal[] centroid = filled(BigDecimal.ZERO);
        BigDecimal[] competition = filled(BigDecimal.ZERO);
        // Dim 0: high agreement; dim 1: disagreement that should be down-weighted.
        centroid[0] = BigDecimal.ONE;
        competition[0] = BigDecimal.ONE;
        centroid[1] = BigDecimal.ONE;
        competition[1] = BigDecimal.ONE.negate();

        BigDecimal[] confA = filled(BigDecimal.ONE);
        BigDecimal[] confB = filled(BigDecimal.ONE);
        // Low confidence on disagreeing dimension → weight 0.5.
        confA[1] = new BigDecimal("0.20");
        confB[1] = new BigDecimal("0.20");

        AlignmentResult lowConf =
                CompetitionAlignment.align(centroid, competition, confA, confB);

        BigDecimal[] fullConf = filled(BigDecimal.ONE);
        AlignmentResult full =
                CompetitionAlignment.align(centroid, competition, fullConf, fullConf);

        assertTrue(lowConf.available() && full.available());
        // Down-weighting the disagreeing dim improves alignment vs full confidence.
        assertTrue(lowConf.unitIntervalScore().compareTo(full.unitIntervalScore()) > 0);
    }

    @Test
    void unavailableWhenWeightedNormZero() {
        AlignmentResult result = CompetitionAlignment.align(
                filled(BigDecimal.ZERO),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        assertFalse(result.available());
        assertTrue(result.unitIntervalOptional().isEmpty());
    }

    @Test
    void usesCentroidRecommendationWeights() {
        BigDecimal[] values = filled(new BigDecimal("0.5"));
        BigDecimal[] confA = filled(BigDecimal.ONE);
        BigDecimal[] confB = filled(BigDecimal.ONE);
        confA[0] = new BigDecimal("0.1");
        PairCentroid centroid = PairCentroidCalculator.compute(values, values, confA, confB);
        assertEquals(0, centroid.recommendationWeightAt(1).compareTo(bd("0.500000")));
        AlignmentResult result =
                CompetitionAlignment.align(centroid, filled(new BigDecimal("0.5")));
        assertTrue(result.available());
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
