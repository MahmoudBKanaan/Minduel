package com.minduel.perf.matchmaking;

/**
 * Deterministic 32-d affinity helpers for matchmaking microbenchmarks (ticket 2242).
 * Mirrors KB §11.2 confidence-weighted cosine geometry without pulling the full backend module.
 * Values in [-1,1]; confidence in [0,1]. Not a clinical assessment (D-001 / D-005).
 */
public final class VectorMath {

    public static final int DIMS = 32;

    private VectorMath() {}

    /** Deterministic synthetic vector for seed {@code n}. */
    public static double[] valuesFor(long n) {
        double[] v = new double[DIMS];
        for (int i = 0; i < DIMS; i++) {
            long x = n * 37L + i * 17L;
            v[i] = ((x % 2001) - 1000) / 1000.0;
        }
        return v;
    }

    public static double[] confidenceFor(long n) {
        double[] c = new double[DIMS];
        for (int i = 0; i < DIMS; i++) {
            c[i] = (50 + ((n + i * 3) % 51)) / 100.0;
        }
        return c;
    }

    /**
     * Confidence-weighted cosine in [-1, 1], mapped availability when norms vanish.
     * Affinity similarity for ranking uses {@code (cosine + 1) / 2} style via caller if needed.
     */
    public static double weightedCosine(double[] a, double[] b, double[] confA, double[] confB) {
        if (a.length != DIMS || b.length != DIMS || confA.length != DIMS || confB.length != DIMS) {
            throw new IllegalArgumentException("expected " + DIMS + " dimensions");
        }
        double dot = 0.0;
        double na = 0.0;
        double nb = 0.0;
        for (int i = 0; i < DIMS; i++) {
            double w = Math.min(confA[i], confB[i]);
            double wa = a[i] * w;
            double wb = b[i] * w;
            dot += wa * wb;
            na += wa * wa;
            nb += wb * wb;
        }
        if (na == 0.0 || nb == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    /** Exact pair affinity score in [0, 1] from weighted cosine. */
    public static double affinitySimilarity(double[] a, double[] b, double[] confA, double[] confB) {
        double cos = weightedCosine(a, b, confA, confB);
        return (cos + 1.0) / 2.0;
    }

    /** Unweighted cosine for ANN shortlist simulation (pgvector cosine distance analogue). */
    public static double plainCosine(double[] a, double[] b) {
        double dot = 0.0;
        double na = 0.0;
        double nb = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0.0 || nb == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }
}
