package com.minduel.matchmaking.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;

/**
 * Exact pair-score feature bundle (KB §11.3).
 *
 * <p>Holds the objective components used before penalties:
 *
 * <pre>
 * pairScore =
 *   0.55 × affinitySimilarity
 * + 0.15 × interestSimilarity
 * + 0.10 × conversationPreferenceCompatibility
 * + 0.10 × waitingFairness
 * + 0.05 × networkSuitability
 * + 0.05 × controlledDiversity
 * - recentRematchPenalty
 * - safetyRiskPenalty
 * </pre>
 *
 * <p>Affinity may be unavailable when either weighted norm is zero (KB §11.2). Component values that
 * are present are unit-interval scores in {@code [0, 1]} unless noted as non-negative penalties.
 * Protected attributes (nationality, ethnicity, exact location, etc.) are never represented here.
 */
public final class PairFeatures {
    public static final MathContext SCORE_CONTEXT = MathContext.DECIMAL64;
    public static final int SCORE_SCALE = 6;
    public static final RoundingMode SCORE_ROUNDING = RoundingMode.HALF_EVEN;

    public static final BigDecimal WEIGHT_AFFINITY = bd("0.55");
    public static final BigDecimal WEIGHT_INTEREST = bd("0.15");
    public static final BigDecimal WEIGHT_CONVERSATION = bd("0.10");
    public static final BigDecimal WEIGHT_WAITING = bd("0.10");
    public static final BigDecimal WEIGHT_NETWORK = bd("0.05");
    public static final BigDecimal WEIGHT_DIVERSITY = bd("0.05");

    private final BigDecimal affinitySimilarity;
    private final boolean affinityAvailable;
    private final BigDecimal interestSimilarity;
    private final BigDecimal conversationPreferenceCompatibility;
    private final BigDecimal waitingFairness;
    private final BigDecimal networkSuitability;
    private final BigDecimal controlledDiversity;
    private final BigDecimal recentRematchPenalty;
    private final BigDecimal safetyRiskPenalty;

    private PairFeatures(
            BigDecimal affinitySimilarity,
            boolean affinityAvailable,
            BigDecimal interestSimilarity,
            BigDecimal conversationPreferenceCompatibility,
            BigDecimal waitingFairness,
            BigDecimal networkSuitability,
            BigDecimal controlledDiversity,
            BigDecimal recentRematchPenalty,
            BigDecimal safetyRiskPenalty) {
        this.affinitySimilarity = affinitySimilarity;
        this.affinityAvailable = affinityAvailable;
        this.interestSimilarity = interestSimilarity;
        this.conversationPreferenceCompatibility = conversationPreferenceCompatibility;
        this.waitingFairness = waitingFairness;
        this.networkSuitability = networkSuitability;
        this.controlledDiversity = controlledDiversity;
        this.recentRematchPenalty = recentRematchPenalty;
        this.safetyRiskPenalty = safetyRiskPenalty;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Affinity similarity in {@code [0,1]} when available. */
    public Optional<BigDecimal> affinitySimilarity() {
        return affinityAvailable ? Optional.of(affinitySimilarity) : Optional.empty();
    }

    public boolean affinityAvailable() {
        return affinityAvailable;
    }

    public BigDecimal interestSimilarity() {
        return interestSimilarity;
    }

    public BigDecimal conversationPreferenceCompatibility() {
        return conversationPreferenceCompatibility;
    }

    /** Waiting fairness / wait bonus (monotonic with longer wait; never overrides hard filters). */
    public BigDecimal waitingFairness() {
        return waitingFairness;
    }

    /**
     * Coarse region + predicted media viability only — never nationality, ethnicity or exact
     * location.
     */
    public BigDecimal networkSuitability() {
        return networkSuitability;
    }

    /** Moderate non-sensitive dimensional diversity reward. */
    public BigDecimal controlledDiversity() {
        return controlledDiversity;
    }

    /** Non-negative rematch penalty subtracted from the weighted sum. */
    public BigDecimal recentRematchPenalty() {
        return recentRematchPenalty;
    }

    /** Non-negative safety risk penalty; high-risk pairs should be excluded before scoring. */
    public BigDecimal safetyRiskPenalty() {
        return safetyRiskPenalty;
    }

    /**
     * Computes {@code pairScore} per KB §11.3. Returns empty when affinity is unavailable (random
     * mode must not select the candidate).
     */
    public Optional<BigDecimal> pairScore() {
        if (!affinityAvailable) {
            return Optional.empty();
        }
        BigDecimal score = BigDecimal.ZERO;
        score = score.add(WEIGHT_AFFINITY.multiply(affinitySimilarity, SCORE_CONTEXT), SCORE_CONTEXT);
        score = score.add(WEIGHT_INTEREST.multiply(interestSimilarity, SCORE_CONTEXT), SCORE_CONTEXT);
        score = score.add(
                WEIGHT_CONVERSATION.multiply(conversationPreferenceCompatibility, SCORE_CONTEXT),
                SCORE_CONTEXT);
        score = score.add(WEIGHT_WAITING.multiply(waitingFairness, SCORE_CONTEXT), SCORE_CONTEXT);
        score = score.add(WEIGHT_NETWORK.multiply(networkSuitability, SCORE_CONTEXT), SCORE_CONTEXT);
        score = score.add(WEIGHT_DIVERSITY.multiply(controlledDiversity, SCORE_CONTEXT), SCORE_CONTEXT);
        score = score.subtract(recentRematchPenalty, SCORE_CONTEXT);
        score = score.subtract(safetyRiskPenalty, SCORE_CONTEXT);
        return Optional.of(score.setScale(SCORE_SCALE, SCORE_ROUNDING));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    public static final class Builder {
        private BigDecimal affinitySimilarity;
        private boolean affinityAvailable;
        private BigDecimal interestSimilarity = BigDecimal.ZERO;
        private BigDecimal conversationPreferenceCompatibility = BigDecimal.ZERO;
        private BigDecimal waitingFairness = BigDecimal.ZERO;
        private BigDecimal networkSuitability = BigDecimal.ZERO;
        private BigDecimal controlledDiversity = BigDecimal.ZERO;
        private BigDecimal recentRematchPenalty = BigDecimal.ZERO;
        private BigDecimal safetyRiskPenalty = BigDecimal.ZERO;

        public Builder affinityUnavailable() {
            this.affinityAvailable = false;
            this.affinitySimilarity = null;
            return this;
        }

        public Builder affinitySimilarity(BigDecimal value) {
            this.affinitySimilarity = unitInterval(value, "affinitySimilarity");
            this.affinityAvailable = true;
            return this;
        }

        public Builder interestSimilarity(BigDecimal value) {
            this.interestSimilarity = unitInterval(value, "interestSimilarity");
            return this;
        }

        public Builder conversationPreferenceCompatibility(BigDecimal value) {
            this.conversationPreferenceCompatibility =
                    unitInterval(value, "conversationPreferenceCompatibility");
            return this;
        }

        public Builder waitingFairness(BigDecimal value) {
            this.waitingFairness = unitInterval(value, "waitingFairness");
            return this;
        }

        public Builder networkSuitability(BigDecimal value) {
            this.networkSuitability = unitInterval(value, "networkSuitability");
            return this;
        }

        public Builder controlledDiversity(BigDecimal value) {
            this.controlledDiversity = unitInterval(value, "controlledDiversity");
            return this;
        }

        public Builder recentRematchPenalty(BigDecimal value) {
            this.recentRematchPenalty = nonNegative(value, "recentRematchPenalty");
            return this;
        }

        public Builder safetyRiskPenalty(BigDecimal value) {
            this.safetyRiskPenalty = nonNegative(value, "safetyRiskPenalty");
            return this;
        }

        public PairFeatures build() {
            if (affinityAvailable && affinitySimilarity == null) {
                throw new IllegalStateException("affinity similarity required when available");
            }
            return new PairFeatures(
                    affinitySimilarity,
                    affinityAvailable,
                    interestSimilarity,
                    conversationPreferenceCompatibility,
                    waitingFairness,
                    networkSuitability,
                    controlledDiversity,
                    recentRematchPenalty,
                    safetyRiskPenalty);
        }

        private static BigDecimal unitInterval(BigDecimal value, String name) {
            Objects.requireNonNull(value, name);
            if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException(name + " must be in [0, 1]");
            }
            return value;
        }

        private static BigDecimal nonNegative(BigDecimal value, String name) {
            Objects.requireNonNull(value, name);
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(name + " must be non-negative");
            }
            return value;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PairFeatures that)) {
            return false;
        }
        return affinityAvailable == that.affinityAvailable
                && Objects.equals(affinitySimilarity, that.affinitySimilarity)
                && interestSimilarity.equals(that.interestSimilarity)
                && conversationPreferenceCompatibility.equals(that.conversationPreferenceCompatibility)
                && waitingFairness.equals(that.waitingFairness)
                && networkSuitability.equals(that.networkSuitability)
                && controlledDiversity.equals(that.controlledDiversity)
                && recentRematchPenalty.equals(that.recentRematchPenalty)
                && safetyRiskPenalty.equals(that.safetyRiskPenalty);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                affinitySimilarity,
                affinityAvailable,
                interestSimilarity,
                conversationPreferenceCompatibility,
                waitingFairness,
                networkSuitability,
                controlledDiversity,
                recentRematchPenalty,
                safetyRiskPenalty);
    }

    @Override
    public String toString() {
        return "PairFeatures[affinityAvailable="
                + affinityAvailable
                + ", affinity="
                + affinitySimilarity
                + ", interest="
                + interestSimilarity
                + ", conversation="
                + conversationPreferenceCompatibility
                + ", waiting="
                + waitingFairness
                + ", network="
                + networkSuitability
                + ", diversity="
                + controlledDiversity
                + ", rematchPenalty="
                + recentRematchPenalty
                + ", safetyPenalty="
                + safetyRiskPenalty
                + "]";
    }
}
