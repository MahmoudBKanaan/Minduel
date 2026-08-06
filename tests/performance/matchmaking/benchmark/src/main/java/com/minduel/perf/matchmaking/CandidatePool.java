package com.minduel.perf.matchmaking;

/**
 * In-memory eligible candidate pool at launch-critical cardinalities (KB §30.5).
 */
public final class CandidatePool {

    public static final int[] SCALE_POINTS = {100, 1_000, 10_000, 100_000};

    private final int size;
    private final double[][] values;
    private final double[][] confidence;
    private final long[] accountIds;

    public CandidatePool(int size, long seed) {
        if (size < 1) {
            throw new IllegalArgumentException("size must be >= 1");
        }
        this.size = size;
        this.values = new double[size][];
        this.confidence = new double[size][];
        this.accountIds = new long[size];
        for (int i = 0; i < size; i++) {
            long id = seed + i + 1;
            accountIds[i] = id;
            values[i] = VectorMath.valuesFor(id);
            confidence[i] = VectorMath.confidenceFor(id);
        }
    }

    public int size() {
        return size;
    }

    public double[] valuesAt(int i) {
        return values[i];
    }

    public double[] confidenceAt(int i) {
        return confidence[i];
    }

    public long accountIdAt(int i) {
        return accountIds[i];
    }

    /**
     * Exact full-scan ranking: return index of best candidate for seeker.
     */
    public int exactBestIndex(double[] seekerValues, double[] seekerConf) {
        int best = 0;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < size; i++) {
            double score = VectorMath.affinitySimilarity(seekerValues, values[i], seekerConf, confidence[i]);
            // Deterministic tie-break: lower account id wins
            if (score > bestScore || (score == bestScore && accountIds[i] < accountIds[best])) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    /**
     * Simulate pgvector HNSW shortlist then exact re-rank (KB §11.5).
     * Phase 1: plain cosine top-K (ANN stand-in).
     * Phase 2: exact weighted ranking on shortlist only.
     *
     * @return index into full pool of the winner after exact re-rank
     */
    public int annThenExactBest(double[] seekerValues, double[] seekerConf, int shortlistK) {
        int k = Math.min(shortlistK, size);
        int[] topIdx = new int[k];
        double[] topCos = new double[k];
        for (int i = 0; i < k; i++) {
            topIdx[i] = -1;
            topCos[i] = Double.NEGATIVE_INFINITY;
        }
        for (int i = 0; i < size; i++) {
            double cos = VectorMath.plainCosine(seekerValues, values[i]);
            // insert into top-k min-heap style (linear for clarity / fair microbench)
            int worst = 0;
            for (int j = 1; j < k; j++) {
                if (topCos[j] < topCos[worst]) {
                    worst = j;
                }
            }
            if (cos > topCos[worst] || topIdx[worst] < 0) {
                topCos[worst] = cos;
                topIdx[worst] = i;
            }
        }
        int best = topIdx[0];
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int t = 0; t < k; t++) {
            int i = topIdx[t];
            if (i < 0) {
                continue;
            }
            double score = VectorMath.affinitySimilarity(seekerValues, values[i], seekerConf, confidence[i]);
            if (score > bestScore || (score == bestScore && accountIds[i] < accountIds[best])) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    public static boolean isScalePoint(int n) {
        for (int p : SCALE_POINTS) {
            if (p == n) {
                return true;
            }
        }
        return false;
    }
}
