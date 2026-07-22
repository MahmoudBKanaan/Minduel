package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.MaximalMarginalRelevance;
import com.minduel.matchmaking.application.MaximalMarginalRelevance.MmrCandidate;
import com.minduel.matchmaking.application.MaximalMarginalRelevance.MmrSelection;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Four-option MMR diversity and fewer-than-four behaviour (KB §12.3 / BR-011).
 */
final class MaximalMarginalRelevanceTest {

    @Test
    void selectsFourDiverseOptionsWhenPoolIsLarger() {
        List<MmrCandidate> pool = List.of(
                cand("a", "0.99", vec(1, 0)),
                cand("b", "0.98", vec(0.99, 0.01)),
                cand("c", "0.85", vec(0, 1)),
                cand("d", "0.80", vec(-1, 0)),
                cand("e", "0.75", vec(0, -1)),
                cand("f", "0.70", vec(0.7, 0.7)));
        MmrSelection selection = MaximalMarginalRelevance.select(pool);
        assertEquals(4, selection.selected().size());
        assertEquals(4, selection.mmrScores().size());
        // Near-duplicate b should not both appear with a as the only pair when better diversity exists.
        List<Object> ids = selection.selected().stream().map(MmrCandidate::id).toList();
        assertTrue(ids.contains("a") || ids.contains("b"));
        assertTrue(ids.contains("c") || ids.contains("d") || ids.contains("e"));
    }

    @Test
    void fewerThanFourReturnsAllAvailableWithoutPadding() {
        MmrSelection one = MaximalMarginalRelevance.select(List.of(cand("only", "0.5", vec(1, 0))));
        assertEquals(1, one.selected().size());
        assertEquals("only", one.selected().get(0).id());

        MmrSelection three = MaximalMarginalRelevance.select(List.of(
                cand("a", "0.9", vec(1, 0)),
                cand("b", "0.8", vec(0, 1)),
                cand("c", "0.7", vec(-1, 0))));
        assertEquals(3, three.selected().size());
        // Fallback to neutral is handled by RecommendCompetitionsUseCase, not MMR padding.
        assertTrue(three.selected().size() < MaximalMarginalRelevance.DEFAULT_LIMIT);
    }

    @Test
    void prefersDiversityOverSecondNearDuplicate() {
        MmrCandidate a = cand("a", "0.99", vec(1, 0));
        MmrCandidate near = cand("near", "0.98", vec(0.999, 0.001));
        MmrCandidate diverse = cand("diverse", "0.70", vec(0, 1));
        MmrSelection selection = MaximalMarginalRelevance.select(List.of(a, near, diverse), 2);
        assertEquals("a", selection.selected().get(0).id());
        assertEquals("diverse", selection.selected().get(1).id());
    }

    @Test
    void emptyPoolReturnsEmptySelection() {
        MmrSelection selection = MaximalMarginalRelevance.select(List.of());
        assertTrue(selection.selected().isEmpty());
        assertTrue(selection.mmrScores().isEmpty());
    }

    @Test
    void formulaWeightsAreKbDefaults() {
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
}
