package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.MaximalMarginalRelevance.MmrCandidate;
import com.minduel.matchmaking.application.MaximalMarginalRelevance.MmrSelection;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class MaximalMarginalRelevanceTest {

    @Test
    void selectsUpToFourOptions() {
        List<MmrCandidate> pool = List.of(
                cand("a", "0.95", vec(1, 0)),
                cand("b", "0.94", vec(0.99, 0.01)),
                cand("c", "0.80", vec(0, 1)),
                cand("d", "0.75", vec(-1, 0)),
                cand("e", "0.70", vec(0, -1)),
                cand("f", "0.60", vec(0.5, 0.5)));
        MmrSelection selection = MaximalMarginalRelevance.select(pool);
        assertEquals(4, selection.selected().size());
        assertEquals(4, selection.mmrScores().size());
    }

    @Test
    void prefersDiverseOverNearDuplicates() {
        // a and b are near-duplicates; c is different.
        MmrCandidate a = cand("a", "0.99", vec(1, 0));
        MmrCandidate b = cand("b", "0.98", vec(0.999, 0.001));
        MmrCandidate c = cand("c", "0.70", vec(0, 1));
        MmrSelection selection = MaximalMarginalRelevance.select(List.of(a, b, c), 2);
        assertEquals(2, selection.selected().size());
        assertEquals("a", selection.selected().get(0).id());
        // Second pick should be diverse c, not near-duplicate b.
        assertEquals("c", selection.selected().get(1).id());
    }

    @Test
    void mmrFormulaUses075RelevanceAnd025SimilarityPenalty() {
        MmrCandidate first = cand("a", "1.0", vec(1, 0));
        BigDecimal firstScore = MaximalMarginalRelevance.mmrScore(
                first, List.of(), MaximalMarginalRelevance::cosineSimilarity01);
        assertEquals(0, firstScore.compareTo(bd("0.750000")));

        MmrCandidate twin = cand("b", "1.0", vec(1, 0));
        BigDecimal withSim = MaximalMarginalRelevance.mmrScore(
                twin, List.of(first), MaximalMarginalRelevance::cosineSimilarity01);
        // maxSimilarity ≈ 1 → 0.75 - 0.25 = 0.50
        assertEquals(0, withSim.compareTo(bd("0.500000")));
    }

    @Test
    void returnsFewerWhenPoolSmall() {
        MmrSelection selection =
                MaximalMarginalRelevance.select(List.of(cand("only", "0.5", vec(1, 0))), 4);
        assertEquals(1, selection.selected().size());
    }

    @Test
    void weightsMatchKnowledgeBase() {
        assertEquals(0, MaximalMarginalRelevance.RELEVANCE_WEIGHT.compareTo(new BigDecimal("0.75")));
        assertEquals(
                0,
                MaximalMarginalRelevance.SIMILARITY_PENALTY_WEIGHT.compareTo(new BigDecimal("0.25")));
        assertEquals(4, MaximalMarginalRelevance.DEFAULT_LIMIT);
    }

    private static MmrCandidate cand(String id, String relevance, BigDecimal[] embedding) {
        return new MmrCandidate(id, new BigDecimal(relevance), embedding);
    }

    private static BigDecimal[] vec(double x, double y) {
        return new BigDecimal[] {BigDecimal.valueOf(x), BigDecimal.valueOf(y)};
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
