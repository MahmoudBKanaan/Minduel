package com.minduel.perf.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for JMH support types — not load evidence (ticket 2242). */
final class BenchmarkSupportTest {

    @Test
    void scalePointsMatchKbSection305() {
        assertEquals(4, CandidatePool.SCALE_POINTS.length);
        assertTrue(CandidatePool.isScalePoint(100));
        assertTrue(CandidatePool.isScalePoint(1_000));
        assertTrue(CandidatePool.isScalePoint(10_000));
        assertTrue(CandidatePool.isScalePoint(100_000));
    }

    @Test
    void vectorDimsAndBounds() {
        double[] v = VectorMath.valuesFor(1);
        double[] c = VectorMath.confidenceFor(1);
        assertEquals(32, v.length);
        assertEquals(32, c.length);
        for (double x : v) {
            assertTrue(x >= -1.0 && x <= 1.0);
        }
        for (double x : c) {
            assertTrue(x >= 0.0 && x <= 1.0);
        }
    }

    @Test
    void exactRankingDeterministic() {
        CandidatePool pool = new CandidatePool(100, 1L);
        double[] s = VectorMath.valuesFor(5);
        double[] sc = VectorMath.confidenceFor(5);
        int a = pool.exactBestIndex(s, sc);
        int b = pool.exactBestIndex(s, sc);
        assertEquals(a, b);
        assertTrue(a >= 0 && a < 100);
    }

    @Test
    void annPathReturnsValidIndex() {
        CandidatePool pool = new CandidatePool(200, 2L);
        double[] s = VectorMath.valuesFor(9);
        double[] sc = VectorMath.confidenceFor(9);
        int idx = pool.annThenExactBest(s, sc, 32);
        assertTrue(idx >= 0 && idx < 200);
    }

    @Test
    void identicalVectorsHighAffinity() {
        double[] v = VectorMath.valuesFor(3);
        double[] c = VectorMath.confidenceFor(3);
        double sim = VectorMath.affinitySimilarity(v, v, c, c);
        assertTrue(sim > 0.99);
    }
}
