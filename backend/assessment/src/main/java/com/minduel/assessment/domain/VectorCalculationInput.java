package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable calculation bundle for one assessment version (KB §10.4–10.5): ordered responses, per-item
 * weights, item quality coefficients and consistency pairs. Never diagnostic; used only to derive
 * Affinity Vector values and confidence.
 */
public final class VectorCalculationInput {
    private final UUID assessmentVersionId;
    private final List<OrderedResponse> orderedResponses;
    private final Map<UUID, List<ItemWeight>> weightsByItemId;
    private final Map<UUID, BigDecimal> qualityByItemId;
    private final List<ConsistencyPair> consistencyPairs;

    private VectorCalculationInput(
            UUID assessmentVersionId,
            List<OrderedResponse> orderedResponses,
            Map<UUID, List<ItemWeight>> weightsByItemId,
            Map<UUID, BigDecimal> qualityByItemId,
            List<ConsistencyPair> consistencyPairs) {
        this.assessmentVersionId = assessmentVersionId;
        this.orderedResponses = List.copyOf(orderedResponses);
        this.weightsByItemId = Map.copyOf(weightsByItemId);
        this.qualityByItemId = Map.copyOf(qualityByItemId);
        this.consistencyPairs = List.copyOf(consistencyPairs);
    }

    public static VectorCalculationInput of(
            UUID assessmentVersionId,
            List<OrderedResponse> orderedResponses,
            Map<UUID, List<ItemWeight>> weightsByItemId,
            Map<UUID, BigDecimal> qualityByItemId,
            List<ConsistencyPair> consistencyPairs) {
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        Objects.requireNonNull(orderedResponses, "orderedResponses");
        Objects.requireNonNull(weightsByItemId, "weightsByItemId");
        Objects.requireNonNull(qualityByItemId, "qualityByItemId");
        Objects.requireNonNull(consistencyPairs, "consistencyPairs");

        List<OrderedResponse> responses = List.copyOf(orderedResponses);
        if (responses.isEmpty()) {
            throw new IllegalArgumentException("orderedResponses must not be empty");
        }

        Map<UUID, List<ItemWeight>> weights = copyWeights(weightsByItemId);
        Map<UUID, BigDecimal> qualities = copyQualities(qualityByItemId);
        List<ConsistencyPair> pairs = List.copyOf(consistencyPairs);

        validateResponses(responses, weights, qualities);
        validatePairs(pairs, assessmentVersionId);

        return new VectorCalculationInput(assessmentVersionId, responses, weights, qualities, pairs);
    }

    public UUID assessmentVersionId() {
        return assessmentVersionId;
    }

    /** Responses in assessment ordinal order (immutable). */
    public List<OrderedResponse> orderedResponses() {
        return List.copyOf(orderedResponses);
    }

    /** Item id → up to 32 signed dimension weights for that item. */
    public Map<UUID, List<ItemWeight>> weightsByItemId() {
        return Map.copyOf(weightsByItemId);
    }

    /** Item id → quality coefficient in {@code [0, 1]}. */
    public Map<UUID, BigDecimal> qualityByItemId() {
        return Map.copyOf(qualityByItemId);
    }

    public List<ConsistencyPair> consistencyPairs() {
        return List.copyOf(consistencyPairs);
    }

    public int responseCount() {
        return orderedResponses.size();
    }

    public List<ItemWeight> weightsFor(UUID itemId) {
        Objects.requireNonNull(itemId, "itemId");
        List<ItemWeight> weights = weightsByItemId.get(itemId);
        if (weights == null) {
            throw new IllegalArgumentException("no weights for item " + itemId);
        }
        return weights;
    }

    public BigDecimal qualityFor(UUID itemId) {
        Objects.requireNonNull(itemId, "itemId");
        BigDecimal quality = qualityByItemId.get(itemId);
        if (quality == null) {
            throw new IllegalArgumentException("no quality coefficient for item " + itemId);
        }
        return quality;
    }

    /**
     * One answered item in catalogue order for deterministic vector calculation.
     *
     * @param ordinal 1–128 catalogue ordinal
     * @param answer {@code -1} or {@code +1}
     */
    public record OrderedResponse(UUID itemId, int ordinal, short answer) {
        public OrderedResponse {
            Objects.requireNonNull(itemId, "itemId");
            if (ordinal < AssessmentItem.MIN_ORDINAL || ordinal > AssessmentItem.MAX_ORDINAL) {
                throw new IllegalArgumentException("ordinal must be between 1 and 128");
            }
            if (answer != AssessmentResponse.ANSWER_NEGATIVE && answer != AssessmentResponse.ANSWER_POSITIVE) {
                throw new IllegalArgumentException("answer must be -1 or 1");
            }
        }

        public static OrderedResponse of(UUID itemId, int ordinal, short answer) {
            return new OrderedResponse(itemId, ordinal, answer);
        }

        public static OrderedResponse from(AssessmentResponse response, int ordinal) {
            Objects.requireNonNull(response, "response");
            return new OrderedResponse(response.itemId(), ordinal, response.answer());
        }
    }

    private static Map<UUID, List<ItemWeight>> copyWeights(Map<UUID, List<ItemWeight>> source) {
        Map<UUID, List<ItemWeight>> copy = new LinkedHashMap<>();
        for (Map.Entry<UUID, List<ItemWeight>> entry : source.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "weightsByItemId key");
            Objects.requireNonNull(entry.getValue(), "weightsByItemId value");
            List<ItemWeight> rows = List.copyOf(entry.getValue());
            if (rows.isEmpty()) {
                throw new IllegalArgumentException("weights for item " + entry.getKey() + " must not be empty");
            }
            for (ItemWeight weight : rows) {
                if (!weight.assessmentItemId().equals(entry.getKey())) {
                    throw new IllegalArgumentException("item weight item id mismatch");
                }
            }
            copy.put(entry.getKey(), rows);
        }
        return Map.copyOf(copy);
    }

    private static Map<UUID, BigDecimal> copyQualities(Map<UUID, BigDecimal> source) {
        Map<UUID, BigDecimal> copy = new LinkedHashMap<>();
        for (Map.Entry<UUID, BigDecimal> entry : source.entrySet()) {
            Objects.requireNonNull(entry.getKey(), "qualityByItemId key");
            BigDecimal quality = Objects.requireNonNull(entry.getValue(), "qualityByItemId value");
            if (quality.compareTo(BigDecimal.ZERO) < 0 || quality.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("item quality must be between 0 and 1");
            }
            copy.put(entry.getKey(), quality);
        }
        return Map.copyOf(copy);
    }

    private static void validateResponses(
            List<OrderedResponse> responses, Map<UUID, List<ItemWeight>> weights, Map<UUID, BigDecimal> qualities) {
        int previousOrdinal = 0;
        for (OrderedResponse response : responses) {
            if (response.ordinal() <= previousOrdinal) {
                throw new IllegalArgumentException("orderedResponses must be strictly increasing by ordinal");
            }
            previousOrdinal = response.ordinal();
            if (!weights.containsKey(response.itemId())) {
                throw new IllegalArgumentException("missing weights for answered item " + response.itemId());
            }
            if (!qualities.containsKey(response.itemId())) {
                throw new IllegalArgumentException("missing quality for answered item " + response.itemId());
            }
        }
    }

    private static void validatePairs(List<ConsistencyPair> pairs, UUID assessmentVersionId) {
        for (ConsistencyPair pair : pairs) {
            if (!pair.assessmentVersionId().equals(assessmentVersionId)) {
                throw new IllegalArgumentException("consistency pair must belong to the assessment version");
            }
        }
    }
}
