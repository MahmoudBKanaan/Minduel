package com.minduel.assessment.application;

import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.math.MathContext;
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
 * Assessment quality signals (KB §10): answered ratio, consistency contradictions, per-dimension
 * coverage and quality flags. Non-diagnostic.
 */
@Service
public class AssessmentQualityService {
    public static final int EXPECTED_ITEMS = 100;
    public static final int DIMENSIONS = 32;
    private static final MathContext MC = VectorPrecision.INTERMEDIATE;

    public record QualityReport(
            double answeredRatio,
            double consistency,
            double weightedContradictionRate,
            Map<Integer, Double> coverageByDimension,
            Map<String, Object> qualityFlags,
            CompleteAssessmentResult.QualityState qualityState) {
        public QualityReport {
            coverageByDimension = Map.copyOf(coverageByDimension);
            qualityFlags = Map.copyOf(qualityFlags);
            Objects.requireNonNull(qualityState, "qualityState");
        }

        public boolean matchingEligible() {
            return qualityState == CompleteAssessmentResult.QualityState.VALID;
        }
    }

    public QualityReport evaluate(
            List<AssessmentItem> items,
            List<AssessmentResponse> responses,
            List<ConsistencyPair> consistencyPairs,
            Map<UUID, List<ItemWeight>> weightsByItem) {
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(responses, "responses");
        Objects.requireNonNull(consistencyPairs, "consistencyPairs");
        Objects.requireNonNull(weightsByItem, "weightsByItem");

        int expected = items.isEmpty() ? EXPECTED_ITEMS : items.size();
        Set<UUID> answeredItems = new HashSet<>();
        Map<UUID, Short> answerByItem = new HashMap<>();
        for (AssessmentResponse response : responses) {
            answeredItems.add(response.itemId());
            answerByItem.put(response.itemId(), response.answer());
        }
        double answeredRatio = expected == 0 ? 0.0 : (double) answeredItems.size() / (double) expected;

        double contradictionWeight = 0.0;
        double pairWeightTotal = 0.0;
        for (ConsistencyPair pair : consistencyPairs) {
            Short a = answerByItem.get(pair.firstItemId());
            Short b = answerByItem.get(pair.secondItemId());
            if (a == null || b == null) {
                continue;
            }
            double w = pair.weight().doubleValue();
            pairWeightTotal += w;
            boolean sameSign = a.equals(b);
            boolean contradiction =
                    ("SAME".equals(pair.relation()) && !sameSign)
                            || ("OPPOSED".equals(pair.relation()) && sameSign);
            if (contradiction) {
                contradictionWeight += w;
            }
        }
        double weightedContradictionRate =
                pairWeightTotal <= 0.0 ? 0.0 : contradictionWeight / pairWeightTotal;
        double consistency = 1.0 - weightedContradictionRate;

        Map<Integer, Double> coverage = new LinkedHashMap<>();
        for (int d = 1; d <= DIMENSIONS; d++) {
            double totalAbs = 0.0;
            double answeredAbs = 0.0;
            for (AssessmentItem item : items) {
                List<ItemWeight> weights = weightsByItem.getOrDefault(item.id(), List.of());
                for (ItemWeight weight : weights) {
                    if (weight.dimensionId() != d) {
                        continue;
                    }
                    double abs = weight.weight().abs().doubleValue();
                    totalAbs += abs;
                    if (answeredItems.contains(item.id())) {
                        answeredAbs += abs;
                    }
                }
                if (item.hasFullWeightVector()) {
                    double abs = item.weightForDimension(d).abs().doubleValue();
                    // Prefer explicit ItemWeight rows when present; otherwise use embedded vector once.
                    if (weights.isEmpty()) {
                        totalAbs += abs;
                        if (answeredItems.contains(item.id())) {
                            answeredAbs += abs;
                        }
                    }
                }
            }
            coverage.put(d, totalAbs <= 0.0 ? 0.0 : answeredAbs / totalAbs);
        }

        double meanCoverage = coverage.values().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        Map<String, Object> flags = new LinkedHashMap<>();
        flags.put("answeredRatio", round(answeredRatio));
        flags.put("consistency", round(consistency));
        flags.put("weightedContradictionRate", round(weightedContradictionRate));
        flags.put("meanCoverage", round(meanCoverage));
        if (answeredRatio < 1.0) {
            flags.put("incomplete", true);
        }
        if (weightedContradictionRate >= 0.35) {
            flags.put("highContradiction", true);
        }
        if (meanCoverage < 0.5) {
            flags.put("lowCoverage", true);
        }

        CompleteAssessmentResult.QualityState state;
        if (answeredRatio < 1.0 || answeredItems.size() < expected) {
            state = CompleteAssessmentResult.QualityState.RETAKE_REQUIRED;
        } else if (weightedContradictionRate >= 0.35 || meanCoverage < 0.45) {
            state = CompleteAssessmentResult.QualityState.REVIEW_REQUIRED;
        } else if (weightedContradictionRate >= 0.5) {
            state = CompleteAssessmentResult.QualityState.RETAKE_REQUIRED;
        } else {
            state = CompleteAssessmentResult.QualityState.VALID;
        }

        return new QualityReport(
                answeredRatio, consistency, weightedContradictionRate, coverage, flags, state);
    }

    /** Calculates 32-dimensional vector values from binary answers and item weights. */
    public float[] calculateVectorValues(
            List<AssessmentItem> items,
            List<AssessmentResponse> responses,
            Map<UUID, List<ItemWeight>> weightsByItem) {
        Map<UUID, Short> answerByItem = new HashMap<>();
        for (AssessmentResponse response : responses) {
            answerByItem.put(response.itemId(), response.answer());
        }
        float[] values = new float[DIMENSIONS];
        for (int d = 1; d <= DIMENSIONS; d++) {
            double num = 0.0;
            double den = 0.0;
            for (AssessmentItem item : items) {
                Short answer = answerByItem.get(item.id());
                if (answer == null) {
                    continue;
                }
                double w = weightFor(item, d, weightsByItem);
                if (item.reverseKey()) {
                    answer = (short) -answer;
                }
                num += w * answer;
                den += Math.abs(w);
            }
            double raw = den <= 0.0 ? 0.0 : num / den;
            values[d - 1] = (float) Math.max(-1.0, Math.min(1.0, raw));
        }
        return values;
    }

    public BigDecimal[] confidenceFromCoverage(Map<Integer, Double> coverageByDimension, double consistency, double answeredRatio) {
        BigDecimal[] confidence = new BigDecimal[DIMENSIONS];
        for (int d = 1; d <= DIMENSIONS; d++) {
            double coverage = coverageByDimension.getOrDefault(d, 0.0);
            // Simplified blend of KB confidence ingredients (without per-dimension item_quality_k).
            double conf = 0.35 * coverage + 0.30 * consistency + 0.20 * answeredRatio + 0.15 * coverage;
            conf = Math.max(0.0, Math.min(1.0, conf));
            confidence[d - 1] = VectorPrecision.toPersisted(BigDecimal.valueOf(conf));
        }
        return confidence;
    }

    private static double weightFor(AssessmentItem item, int dimension, Map<UUID, List<ItemWeight>> weightsByItem) {
        List<ItemWeight> weights = weightsByItem.getOrDefault(item.id(), List.of());
        for (ItemWeight weight : weights) {
            if (weight.dimensionId() == dimension) {
                return weight.weight().doubleValue();
            }
        }
        if (item.hasFullWeightVector()) {
            return item.weightForDimension(dimension).doubleValue();
        }
        return 0.0;
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).round(MC).doubleValue();
    }
}
