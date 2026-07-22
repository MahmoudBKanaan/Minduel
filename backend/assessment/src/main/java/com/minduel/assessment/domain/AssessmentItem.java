package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Version-owned binary assessment item (KB affinity model). Models stable ID, ordinal, reverse key,
 * quality coefficient and exactly 32 signed dimension weights when fully specified for production.
 */
public record AssessmentItem(
        UUID id,
        UUID assessmentVersionId,
        String stableKey,
        int ordinal,
        boolean reverseKey,
        BigDecimal itemQuality,
        String lifecycle,
        List<BigDecimal> signedWeights) {
    public static final int DIMENSION_COUNT = 32;
    public static final int MIN_ORDINAL = 1;
    public static final int MAX_ORDINAL = 100;

    public AssessmentItem {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        stableKey = Objects.requireNonNull(stableKey, "stableKey").trim();
        if (stableKey.isEmpty() || stableKey.length() > 80) {
            throw new IllegalArgumentException("stableKey must contain 1 to 80 characters");
        }
        if (ordinal < MIN_ORDINAL || ordinal > MAX_ORDINAL) {
            throw new IllegalArgumentException("ordinal must be between 1 and 100");
        }
        Objects.requireNonNull(itemQuality, "itemQuality");
        if (itemQuality.compareTo(BigDecimal.ZERO) < 0 || itemQuality.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("itemQuality must be between 0 and 1");
        }
        lifecycle = Objects.requireNonNull(lifecycle, "lifecycle").trim();
        if (!lifecycle.equals("DRAFT") && !lifecycle.equals("ACTIVE") && !lifecycle.equals("RETIRED")) {
            throw new IllegalArgumentException("unsupported lifecycle");
        }
        signedWeights = normalizeWeights(signedWeights);
        if (lifecycle.equals("ACTIVE") && signedWeights.size() != DIMENSION_COUNT) {
            throw new IllegalArgumentException("active items require exactly 32 signed weights");
        }
    }

    /** Persistence-friendly constructor without weights (loaded separately via item_weight). */
    public static AssessmentItem metadata(
            UUID id,
            UUID assessmentVersionId,
            String stableKey,
            int ordinal,
            boolean reverseKey,
            BigDecimal itemQuality,
            String lifecycle) {
        return new AssessmentItem(
                id, assessmentVersionId, stableKey, ordinal, reverseKey, itemQuality, lifecycle, List.of());
    }

    public static AssessmentItem withWeights(AssessmentItem metadata, List<BigDecimal> signedWeights) {
        Objects.requireNonNull(metadata, "metadata");
        return new AssessmentItem(
                metadata.id(),
                metadata.assessmentVersionId(),
                metadata.stableKey(),
                metadata.ordinal(),
                metadata.reverseKey(),
                metadata.itemQuality(),
                metadata.lifecycle(),
                signedWeights);
    }

    /** Stable catalogue identity for this version row (stable_key). */
    public String stableId() {
        return stableKey;
    }

    public BigDecimal qualityCoefficient() {
        return itemQuality;
    }

    public boolean hasFullWeightVector() {
        return signedWeights.size() == DIMENSION_COUNT;
    }

    public BigDecimal weightForDimension(int dimensionId) {
        if (dimensionId < 1 || dimensionId > DIMENSION_COUNT) {
            throw new IllegalArgumentException("dimensionId must be between 1 and 32");
        }
        if (!hasFullWeightVector()) {
            throw new IllegalStateException("item does not carry a full 32-weight vector");
        }
        return signedWeights.get(dimensionId - 1);
    }

    private static List<BigDecimal> normalizeWeights(List<BigDecimal> weights) {
        if (weights == null || weights.isEmpty()) {
            return List.of();
        }
        if (weights.size() != DIMENSION_COUNT) {
            throw new IllegalArgumentException("signedWeights must contain exactly 32 values or be empty");
        }
        List<BigDecimal> copy = new ArrayList<>(DIMENSION_COUNT);
        for (BigDecimal weight : weights) {
            Objects.requireNonNull(weight, "weight");
            if (weight.compareTo(BigDecimal.ONE.negate()) < 0 || weight.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("each signed weight must be between -1 and 1");
            }
            copy.add(weight);
        }
        return List.copyOf(copy);
    }
}
