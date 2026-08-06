package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Maximal marginal relevance for four-option competition diversity (KB §12.3).
 *
 * <pre>
 * MMR(candidate) = 0.75 × relevance(candidate) − 0.25 × maxSimilarity(candidate, alreadySelected)
 * </pre>
 *
 * <p>Selects up to four options that remain relevant without near-duplicate clustering.
 */
public final class MaximalMarginalRelevance {
    public static final int DEFAULT_LIMIT = 4;
    public static final BigDecimal RELEVANCE_WEIGHT = new BigDecimal("0.75");
    public static final BigDecimal SIMILARITY_PENALTY_WEIGHT = new BigDecimal("0.25");
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private MaximalMarginalRelevance() {}

    /**
     * Candidate with identity, unit-interval relevance, and optional embedding for similarity.
     *
     * @param id opaque option id (e.g. competition version id)
     * @param relevance unit-interval relevance score in {@code [0, 1]}
     * @param embedding optional feature vector for pairwise similarity; when null, similarity is 0
     */
    public record MmrCandidate(Object id, BigDecimal relevance, BigDecimal[] embedding) {
        public MmrCandidate {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(relevance, "relevance");
            if (relevance.compareTo(BigDecimal.ZERO) < 0 || relevance.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("relevance must be in [0, 1]");
            }
            if (embedding != null) {
                for (BigDecimal v : embedding) {
                    Objects.requireNonNull(v, "embedding element");
                }
                embedding = embedding.clone();
            }
        }

        @Override
        public BigDecimal[] embedding() {
            return embedding == null ? null : embedding.clone();
        }
    }

    public record MmrSelection(List<MmrCandidate> selected, List<BigDecimal> mmrScores) {
        public MmrSelection {
            selected = List.copyOf(Objects.requireNonNull(selected, "selected"));
            mmrScores = List.copyOf(Objects.requireNonNull(mmrScores, "mmrScores"));
            if (selected.size() != mmrScores.size()) {
                throw new IllegalArgumentException("selected and mmrScores size mismatch");
            }
        }
    }

    /** Selects up to {@link #DEFAULT_LIMIT} candidates. */
    public static MmrSelection select(List<MmrCandidate> rankedByRelevance) {
        return select(rankedByRelevance, DEFAULT_LIMIT, MaximalMarginalRelevance::cosineSimilarity01);
    }

    public static MmrSelection select(List<MmrCandidate> candidates, int limit) {
        return select(candidates, limit, MaximalMarginalRelevance::cosineSimilarity01);
    }

    /**
     * @param similarity function returning unit-interval similarity in {@code [0, 1]}
     */
    public static MmrSelection select(
            List<MmrCandidate> candidates, int limit, BiFunction<MmrCandidate, MmrCandidate, BigDecimal> similarity) {
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(similarity, "similarity");
        if (limit < 1 || limit > 16) {
            throw new IllegalArgumentException("limit out of range");
        }
        if (candidates.isEmpty()) {
            return new MmrSelection(List.of(), List.of());
        }

        List<MmrCandidate> pool = new ArrayList<>(candidates);
        // Prefer higher relevance when starting.
        pool.sort(Comparator.comparing(MmrCandidate::relevance).reversed());

        List<MmrCandidate> selected = new ArrayList<>();
        List<BigDecimal> scores = new ArrayList<>();

        while (selected.size() < limit && !pool.isEmpty()) {
            MmrCandidate best = null;
            BigDecimal bestMmr = null;
            int bestIndex = -1;
            for (int i = 0; i < pool.size(); i++) {
                MmrCandidate c = pool.get(i);
                BigDecimal mmr = mmrScore(c, selected, similarity);
                if (best == null || mmr.compareTo(bestMmr) > 0) {
                    best = c;
                    bestMmr = mmr;
                    bestIndex = i;
                }
            }
            selected.add(best);
            scores.add(bestMmr.setScale(SCALE, ROUNDING));
            pool.remove(bestIndex);
        }
        return new MmrSelection(selected, scores);
    }

    public static BigDecimal mmrScore(
            MmrCandidate candidate,
            List<MmrCandidate> alreadySelected,
            BiFunction<MmrCandidate, MmrCandidate, BigDecimal> similarity) {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(alreadySelected, "alreadySelected");
        Objects.requireNonNull(similarity, "similarity");

        BigDecimal maxSim = BigDecimal.ZERO;
        for (MmrCandidate selected : alreadySelected) {
            BigDecimal sim = similarity.apply(candidate, selected);
            if (sim.compareTo(maxSim) > 0) {
                maxSim = sim;
            }
        }
        return RELEVANCE_WEIGHT
                .multiply(candidate.relevance(), MATH)
                .subtract(SIMILARITY_PENALTY_WEIGHT.multiply(maxSim, MATH), MATH)
                .setScale(SCALE, ROUNDING);
    }

    /** Non-negative cosine similarity in {@code [0, 1]}; 0 when missing, zero or opposed. */
    public static BigDecimal cosineSimilarity01(MmrCandidate a, MmrCandidate b) {
        BigDecimal[] x = a.embedding();
        BigDecimal[] y = b.embedding();
        if (x == null || y == null || x.length == 0 || y.length != x.length) {
            return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        }
        double dot = 0;
        double nx = 0;
        double ny = 0;
        for (int i = 0; i < x.length; i++) {
            double xi = x[i].doubleValue();
            double yi = y[i].doubleValue();
            dot += xi * yi;
            nx += xi * xi;
            ny += yi * yi;
        }
        if (nx == 0.0d || ny == 0.0d) {
            return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        }
        double cosine = dot / (Math.sqrt(nx) * Math.sqrt(ny));
        if (cosine < 0.0d) {
            cosine = 0.0d;
        } else if (cosine > 1.0d) {
            cosine = 1.0d;
        }
        return BigDecimal.valueOf(cosine).setScale(SCALE, ROUNDING);
    }

    /** Convenience: project candidates with a relevance extractor. */
    public static <T> List<MmrCandidate> map(
            List<T> items,
            Function<T, Object> idFn,
            Function<T, BigDecimal> relevanceFn,
            Function<T, BigDecimal[]> embeddingFn) {
        Objects.requireNonNull(items, "items");
        List<MmrCandidate> out = new ArrayList<>(items.size());
        for (T item : items) {
            out.add(new MmrCandidate(idFn.apply(item), relevanceFn.apply(item), embeddingFn.apply(item)));
        }
        return out;
    }
}
