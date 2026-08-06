package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.WeightedCosineSimilarity.Result;
import com.minduel.matchmaking.domain.PairFeatures;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Exact pair-score calculation (KB §11.2–§11.3) with versioned algorithm/config identity for
 * durable match audit ({@code algorithmVersion} + config version on reservations).
 *
 * <pre>
 * pairScore =
 *   0.55 × affinity + 0.15 × interest + 0.10 × conversation
 * + 0.10 × waiting + 0.05 × network + 0.05 × controlledDiversity
 * − rematchPenalty − safetyPenalty
 * </pre>
 */
public final class PairScoreCalculator {
    /** Durable algorithm family version stored on match reservations. */
    public static final String ALGORITHM_VERSION = "matching-v1";
    /** Matching-objective / weight configuration version (config/matching/matching-objective.json). */
    public static final String CONFIG_VERSION = "1.0";

    public static final String CONTROL_ID = "MINDUEL-MATCHING-OBJECTIVE";

    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private final String algorithmVersion;
    private final String configVersion;

    public PairScoreCalculator() {
        this(ALGORITHM_VERSION, CONFIG_VERSION);
    }

    public PairScoreCalculator(String algorithmVersion, String configVersion) {
        this.algorithmVersion = requireVersion(algorithmVersion, "algorithmVersion");
        this.configVersion = requireVersion(configVersion, "configVersion");
    }

    public String algorithmVersion() {
        return algorithmVersion;
    }

    public String configVersion() {
        return configVersion;
    }

    /**
     * Input bundle for exact pair scoring. Vectors are 32-d affinity values and confidences.
     * Protected attributes are not accepted.
     */
    public record ScoreInput(
            BigDecimal[] valuesA,
            BigDecimal[] valuesB,
            BigDecimal[] confidenceA,
            BigDecimal[] confidenceB,
            boolean interestMatchingConsentA,
            boolean interestMatchingConsentB,
            Duration waitA,
            Duration waitB,
            String regionGroupA,
            String regionGroupB,
            NetworkSuitability.MediaViability mediaViabilityA,
            NetworkSuitability.MediaViability mediaViabilityB,
            BigDecimal recentRematchPenalty,
            BigDecimal safetyRiskPenalty,
            BigDecimal[] baseWeights) {
        public ScoreInput {
            Objects.requireNonNull(valuesA, "valuesA");
            Objects.requireNonNull(valuesB, "valuesB");
            Objects.requireNonNull(confidenceA, "confidenceA");
            Objects.requireNonNull(confidenceB, "confidenceB");
            Objects.requireNonNull(waitA, "waitA");
            Objects.requireNonNull(waitB, "waitB");
            Objects.requireNonNull(regionGroupA, "regionGroupA");
            Objects.requireNonNull(regionGroupB, "regionGroupB");
            Objects.requireNonNull(mediaViabilityA, "mediaViabilityA");
            Objects.requireNonNull(mediaViabilityB, "mediaViabilityB");
            recentRematchPenalty = nonNegative(recentRematchPenalty, "recentRematchPenalty");
            safetyRiskPenalty = nonNegative(safetyRiskPenalty, "safetyRiskPenalty");
            if (baseWeights != null && baseWeights.length != WeightedCosineSimilarity.DIMENSION_COUNT) {
                throw new IllegalArgumentException("baseWeights must have length 32");
            }
            valuesA = Arrays.copyOf(valuesA, valuesA.length);
            valuesB = Arrays.copyOf(valuesB, valuesB.length);
            confidenceA = Arrays.copyOf(confidenceA, confidenceA.length);
            confidenceB = Arrays.copyOf(confidenceB, confidenceB.length);
            baseWeights = baseWeights == null ? null : Arrays.copyOf(baseWeights, baseWeights.length);
        }

        @Override
        public BigDecimal[] valuesA() {
            return Arrays.copyOf(valuesA, valuesA.length);
        }

        @Override
        public BigDecimal[] valuesB() {
            return Arrays.copyOf(valuesB, valuesB.length);
        }

        @Override
        public BigDecimal[] confidenceA() {
            return Arrays.copyOf(confidenceA, confidenceA.length);
        }

        @Override
        public BigDecimal[] confidenceB() {
            return Arrays.copyOf(confidenceB, confidenceB.length);
        }

        @Override
        public BigDecimal[] baseWeights() {
            return baseWeights == null ? null : Arrays.copyOf(baseWeights, baseWeights.length);
        }
    }

    /**
     * Persisted scoring outcome: optional pair score (empty when affinity unavailable), feature
     * components, versions, and a JSON-ready component map for {@code score_components}.
     */
    public record ScoreResult(
            boolean available,
            BigDecimal pairScore,
            PairFeatures features,
            String algorithmVersion,
            String configVersion,
            BigDecimal minimumPairScoreThreshold,
            Duration longerWait,
            boolean meetsSoftThreshold,
            Map<String, Object> scoreComponents) {
        public ScoreResult {
            Objects.requireNonNull(features, "features");
            Objects.requireNonNull(algorithmVersion, "algorithmVersion");
            Objects.requireNonNull(configVersion, "configVersion");
            Objects.requireNonNull(minimumPairScoreThreshold, "minimumPairScoreThreshold");
            Objects.requireNonNull(longerWait, "longerWait");
            scoreComponents = Map.copyOf(Objects.requireNonNull(scoreComponents, "scoreComponents"));
            if (available) {
                Objects.requireNonNull(pairScore, "pairScore");
            } else {
                pairScore = null;
            }
        }

        public Optional<BigDecimal> pairScoreOptional() {
            return available ? Optional.of(pairScore) : Optional.empty();
        }
    }

    public ScoreResult calculate(ScoreInput input) {
        Objects.requireNonNull(input, "input");

        Result affinity = input.baseWeights() == null
                ? WeightedCosineSimilarity.compute(
                        input.valuesA(), input.valuesB(), input.confidenceA(), input.confidenceB())
                : WeightedCosineSimilarity.compute(
                        input.valuesA(),
                        input.valuesB(),
                        input.confidenceA(),
                        input.confidenceB(),
                        input.baseWeights());

        BigDecimal interest = InterestSimilarity.compute(
                input.valuesA(), input.valuesB(), input.interestMatchingConsentA(), input.interestMatchingConsentB());
        BigDecimal conversation = ConversationCompatibility.compute(input.valuesA(), input.valuesB());
        BigDecimal waiting = WaitingFairnessBonus.bonusForPair(input.waitA(), input.waitB());
        BigDecimal network = NetworkSuitability.compute(
                input.regionGroupA(), input.regionGroupB(), input.mediaViabilityA(), input.mediaViabilityB());
        BigDecimal diversity = controlledDiversity(input.valuesA(), input.valuesB());

        Duration longer = input.waitA().compareTo(input.waitB()) >= 0 ? input.waitA() : input.waitB();
        BigDecimal minThreshold = WaitingFairnessBonus.minimumPairScoreForWait(longer);

        PairFeatures.Builder featuresBuilder = PairFeatures.builder()
                .interestSimilarity(interest)
                .conversationPreferenceCompatibility(conversation)
                .waitingFairness(waiting)
                .networkSuitability(network)
                .controlledDiversity(diversity)
                .recentRematchPenalty(input.recentRematchPenalty())
                .safetyRiskPenalty(input.safetyRiskPenalty());

        if (!affinity.available()) {
            PairFeatures features = featuresBuilder.affinityUnavailable().build();
            return new ScoreResult(
                    false,
                    null,
                    features,
                    algorithmVersion,
                    configVersion,
                    minThreshold,
                    longer,
                    false,
                    toComponents(features, null, algorithmVersion, configVersion, minThreshold, longer));
        }

        PairFeatures features = featuresBuilder
                .affinitySimilarity(affinity.affinitySimilarity())
                .build();
        BigDecimal pairScore = features.pairScore().orElseThrow();
        boolean meets = WaitingFairnessBonus.meetsSoftThreshold(pairScore, longer);

        return new ScoreResult(
                true,
                pairScore,
                features,
                algorithmVersion,
                configVersion,
                minThreshold,
                longer,
                meets,
                toComponents(features, pairScore, algorithmVersion, configVersion, minThreshold, longer));
    }

    /**
     * Moderate non-sensitive diversity reward (KB controlled diversity): mean absolute difference on
     * non-interest, non-protected conversation-neutral epistemic dims 12–16, mapped so moderate
     * difference (~0.5 mean abs) scores highest.
     */
    static BigDecimal controlledDiversity(BigDecimal[] valuesA, BigDecimal[] valuesB) {
        // Dimensions 12–16 (epistemic style) — not protected attributes, not interests.
        int[] dims = {12, 13, 14, 15, 16};
        BigDecimal sumDiff = BigDecimal.ZERO;
        for (int dim : dims) {
            int i = dim - 1;
            sumDiff = sumDiff.add(valuesA[i].subtract(valuesB[i], MATH).abs(), MATH);
        }
        BigDecimal meanAbs = sumDiff.divide(BigDecimal.valueOf(dims.length), MATH);
        // Peak at difference 0.5 (mean abs on [-1,1] scale): score = 1 - |meanAbs - 0.5| / 0.5
        BigDecimal peak = bd("0.5");
        BigDecimal score =
                BigDecimal.ONE.subtract(meanAbs.subtract(peak, MATH).abs().divide(peak, MATH), MATH);
        if (score.compareTo(BigDecimal.ZERO) < 0) {
            score = BigDecimal.ZERO;
        } else if (score.compareTo(BigDecimal.ONE) > 0) {
            score = BigDecimal.ONE;
        }
        return score.setScale(SCALE, ROUNDING);
    }

    private static Map<String, Object> toComponents(
            PairFeatures features,
            BigDecimal pairScore,
            String algorithmVersion,
            String configVersion,
            BigDecimal minThreshold,
            Duration longerWait) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("algorithmVersion", algorithmVersion);
        map.put("configVersion", configVersion);
        map.put("controlId", CONTROL_ID);
        map.put("affinityAvailable", features.affinityAvailable());
        features.affinitySimilarity().ifPresent(v -> map.put("affinitySimilarity", v.toPlainString()));
        map.put("interestSimilarity", features.interestSimilarity().toPlainString());
        map.put(
                "conversationPreferenceCompatibility",
                features.conversationPreferenceCompatibility().toPlainString());
        map.put("waitingFairness", features.waitingFairness().toPlainString());
        map.put("networkSuitability", features.networkSuitability().toPlainString());
        map.put("controlledDiversity", features.controlledDiversity().toPlainString());
        map.put("recentRematchPenalty", features.recentRematchPenalty().toPlainString());
        map.put("safetyRiskPenalty", features.safetyRiskPenalty().toPlainString());
        if (pairScore != null) {
            map.put("pairScore", pairScore.toPlainString());
        }
        map.put("minimumPairScoreThreshold", minThreshold.toPlainString());
        map.put("longerWaitSeconds", longerWait.getSeconds());
        map.put(
                "weights",
                Map.of(
                        "affinitySimilarity", PairFeatures.WEIGHT_AFFINITY.toPlainString(),
                        "interestSimilarity", PairFeatures.WEIGHT_INTEREST.toPlainString(),
                        "conversationPreferenceCompatibility", PairFeatures.WEIGHT_CONVERSATION.toPlainString(),
                        "waitingFairness", PairFeatures.WEIGHT_WAITING.toPlainString(),
                        "networkSuitability", PairFeatures.WEIGHT_NETWORK.toPlainString(),
                        "controlledDiversity", PairFeatures.WEIGHT_DIVERSITY.toPlainString()));
        return map;
    }

    private static String requireVersion(String value, String name) {
        Objects.requireNonNull(value, name);
        String trimmed = value.strip();
        if (trimmed.isEmpty() || trimmed.length() > 40) {
            throw new IllegalArgumentException(name + " must contain 1..40 characters");
        }
        return trimmed;
    }

    private static BigDecimal nonNegative(BigDecimal value, String name) {
        Objects.requireNonNull(value, name);
        if (value.signum() < 0) {
            throw new IllegalArgumentException(name + " must be non-negative");
        }
        return value;
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    /** Convenience zeros confidence vector (tests / neutral). */
    public static BigDecimal[] unitConfidences() {
        BigDecimal[] c = new BigDecimal[WeightedCosineSimilarity.DIMENSION_COUNT];
        Arrays.fill(c, BigDecimal.ONE);
        return c;
    }
}
