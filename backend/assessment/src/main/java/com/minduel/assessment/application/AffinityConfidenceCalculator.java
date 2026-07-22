package com.minduel.assessment.application;

import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Per-dimension Affinity confidence (KB §10.5). Non-diagnostic.
 *
 * <pre>
 *   answered_ratio = answered_items / expected_items
 *   consistency    = 1 - weighted_contradiction_rate
 *   coverage_k     = Σ_answered |w_i,k| / Σ_catalogue |w_i,k|
 *   item_quality_k = weighted mean quality of contributing answered items
 *   confidence_k   = clamp(
 *       0.35 × coverage_k +
 *       0.30 × consistency +
 *       0.20 × answered_ratio +
 *       0.15 × item_quality_k,
 *       0, 1)
 * </pre>
 *
 * When catalogue absolute weight for dimension k is zero, {@code coverage_k = 0} and {@code
 * confidence_k = 0} for that dimension (KB zero-denominator rule for confidence).
 *
 * <p>Intermediate arithmetic uses {@link MathContext#DECIMAL64}; persisted confidence uses six
 * decimals with HALF_EVEN ({@link VectorPrecision}).
 */
@Service
public class AffinityConfidenceCalculator {
    public static final int DIMENSIONS = AffinityConfidence32.DIMENSION_COUNT;
    public static final int DEFAULT_EXPECTED_ITEMS = 100;

    public static final BigDecimal WEIGHT_COVERAGE = new BigDecimal("0.35");
    public static final BigDecimal WEIGHT_CONSISTENCY = new BigDecimal("0.30");
    public static final BigDecimal WEIGHT_ANSWERED_RATIO = new BigDecimal("0.20");
    public static final BigDecimal WEIGHT_ITEM_QUALITY = new BigDecimal("0.15");

    private static final MathContext MC = VectorPrecision.INTERMEDIATE;

    public record ConfidenceBreakdown(
            BigDecimal answeredRatio,
            BigDecimal consistency,
            BigDecimal weightedContradictionRate,
            Map<Integer, BigDecimal> coverageByDimension,
            Map<Integer, BigDecimal> itemQualityByDimension,
            AffinityConfidence32 confidence) {
        public ConfidenceBreakdown {
            Objects.requireNonNull(answeredRatio, "answeredRatio");
            Objects.requireNonNull(consistency, "consistency");
            Objects.requireNonNull(weightedContradictionRate, "weightedContradictionRate");
            coverageByDimension = Map.copyOf(coverageByDimension);
            itemQualityByDimension = Map.copyOf(itemQualityByDimension);
            Objects.requireNonNull(confidence, "confidence");
        }
    }

    /**
     * Calculates confidence for all 32 dimensions from a version-scoped calculation input. Catalogue
     * weights are taken as the union of {@code weightsByItemId} keys (answered + any additional
     * catalogue items present in the map).
     */
    public AffinityConfidence32 calculate(VectorCalculationInput input) {
        return calculate(input, DEFAULT_EXPECTED_ITEMS).confidence();
    }

    public ConfidenceBreakdown calculate(VectorCalculationInput input, int expectedItems) {
        Objects.requireNonNull(input, "input");
        if (expectedItems < 1) {
            throw new IllegalArgumentException("expectedItems must be positive");
        }

        Set<UUID> answered = new HashSet<>();
        Map<UUID, Short> answerByItem = new HashMap<>();
        for (OrderedResponse response : input.orderedResponses()) {
            answered.add(response.itemId());
            answerByItem.put(response.itemId(), response.answer());
        }

        BigDecimal answeredRatio = BigDecimal.valueOf(answered.size())
                .divide(BigDecimal.valueOf(expectedItems), MC)
                .min(BigDecimal.ONE);

        ContradictionStats contradiction = weightedContradiction(input.consistencyPairs(), answerByItem);
        BigDecimal consistency = BigDecimal.ONE.subtract(contradiction.rate(), MC);
        if (consistency.compareTo(BigDecimal.ZERO) < 0) {
            consistency = BigDecimal.ZERO;
        }

        Map<Integer, BigDecimal> coverageByDimension = new LinkedHashMap<>();
        Map<Integer, BigDecimal> itemQualityByDimension = new LinkedHashMap<>();
        List<BigDecimal> confidenceValues = new ArrayList<>(DIMENSIONS);

        for (int d = 1; d <= DIMENSIONS; d++) {
            CoverageQuality cq = coverageAndItemQuality(input, answered, (short) d);
            coverageByDimension.put(d, cq.coverage());
            itemQualityByDimension.put(d, cq.itemQuality());

            if (cq.catalogueAbsWeight().signum() == 0) {
                // KB: zero denominator for dimension → confidence_k = 0
                confidenceValues.add(BigDecimal.ZERO);
                continue;
            }

            BigDecimal conf = WEIGHT_COVERAGE
                    .multiply(cq.coverage(), MC)
                    .add(WEIGHT_CONSISTENCY.multiply(consistency, MC), MC)
                    .add(WEIGHT_ANSWERED_RATIO.multiply(answeredRatio, MC), MC)
                    .add(WEIGHT_ITEM_QUALITY.multiply(cq.itemQuality(), MC), MC);
            confidenceValues.add(clamp01(conf));
        }

        return new ConfidenceBreakdown(
                scale(answeredRatio),
                scale(consistency),
                scale(contradiction.rate()),
                scaleMap(coverageByDimension),
                scaleMap(itemQualityByDimension),
                AffinityConfidence32.of(confidenceValues));
    }

    private static ContradictionStats weightedContradiction(
            List<ConsistencyPair> pairs, Map<UUID, Short> answerByItem) {
        BigDecimal contradictionWeight = BigDecimal.ZERO;
        BigDecimal pairWeightTotal = BigDecimal.ZERO;
        for (ConsistencyPair pair : pairs) {
            Short a = answerByItem.get(pair.firstItemId());
            Short b = answerByItem.get(pair.secondItemId());
            if (a == null || b == null) {
                continue;
            }
            BigDecimal w = pair.weight();
            pairWeightTotal = pairWeightTotal.add(w, MC);
            boolean sameSign = a.equals(b);
            boolean contradiction =
                    ("SAME".equals(pair.relation()) && !sameSign)
                            || ("OPPOSED".equals(pair.relation()) && sameSign);
            if (contradiction) {
                contradictionWeight = contradictionWeight.add(w, MC);
            }
        }
        if (pairWeightTotal.signum() == 0) {
            return new ContradictionStats(BigDecimal.ZERO);
        }
        return new ContradictionStats(contradictionWeight.divide(pairWeightTotal, MC));
    }

    private static CoverageQuality coverageAndItemQuality(
            VectorCalculationInput input, Set<UUID> answered, short dimensionId) {
        BigDecimal catalogueAbs = BigDecimal.ZERO;
        BigDecimal answeredAbs = BigDecimal.ZERO;
        BigDecimal qualityNumerator = BigDecimal.ZERO;

        for (Map.Entry<UUID, List<ItemWeight>> entry : input.weightsByItemId().entrySet()) {
            UUID itemId = entry.getKey();
            BigDecimal w = weightForDimension(entry.getValue(), dimensionId);
            BigDecimal abs = w.abs();
            catalogueAbs = catalogueAbs.add(abs, MC);
            if (answered.contains(itemId) && abs.signum() != 0) {
                answeredAbs = answeredAbs.add(abs, MC);
                BigDecimal quality = input.qualityByItemId().getOrDefault(itemId, BigDecimal.ZERO);
                qualityNumerator = qualityNumerator.add(abs.multiply(quality, MC), MC);
            }
        }

        if (catalogueAbs.signum() == 0) {
            return new CoverageQuality(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        BigDecimal coverage = answeredAbs.divide(catalogueAbs, MC);
        BigDecimal itemQuality =
                answeredAbs.signum() == 0 ? BigDecimal.ZERO : qualityNumerator.divide(answeredAbs, MC);
        return new CoverageQuality(coverage, itemQuality, catalogueAbs);
    }

    private static BigDecimal weightForDimension(List<ItemWeight> rows, short dimensionId) {
        for (ItemWeight row : rows) {
            if (row.dimensionId() == dimensionId) {
                return row.weight();
            }
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal clamp01(BigDecimal value) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        if (value.compareTo(BigDecimal.ONE) > 0) {
            return BigDecimal.ONE;
        }
        return value;
    }

    private static BigDecimal scale(BigDecimal value) {
        return VectorPrecision.toPersisted(value);
    }

    private static Map<Integer, BigDecimal> scaleMap(Map<Integer, BigDecimal> source) {
        Map<Integer, BigDecimal> out = new LinkedHashMap<>();
        for (Map.Entry<Integer, BigDecimal> e : source.entrySet()) {
            out.put(e.getKey(), scale(e.getValue()));
        }
        return out;
    }

    private record ContradictionStats(BigDecimal rate) {}

    private record CoverageQuality(BigDecimal coverage, BigDecimal itemQuality, BigDecimal catalogueAbsWeight) {}
}
