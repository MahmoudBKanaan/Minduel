package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Restricted derived conversational-affinity representation; never diagnostic. */
public record AffinityVector(
        UUID id,
        UUID accountId,
        UUID assessmentVersionId,
        String vectorVersion,
        String algorithmVersion,
        float[] values,
        BigDecimal[] confidenceValues,
        Map<String, Object> qualityFlags,
        boolean matchingEnabled,
        Instant createdAt,
        Instant supersededAt) {
    public AffinityVector {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        vectorVersion = required(vectorVersion, "vectorVersion");
        algorithmVersion = required(algorithmVersion, "algorithmVersion");
        values = copyValues(values);
        confidenceValues = copyConfidence(confidenceValues);
        qualityFlags = Map.copyOf(Objects.requireNonNull(qualityFlags, "qualityFlags"));
        Objects.requireNonNull(createdAt, "createdAt");
        if (supersededAt != null && supersededAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("supersededAt must not precede createdAt");
        }
    }

    @Override
    public float[] values() {
        return Arrays.copyOf(values, values.length);
    }

    @Override
    public BigDecimal[] confidenceValues() {
        return Arrays.copyOf(confidenceValues, confidenceValues.length);
    }

    private static String required(String value, String name) {
        String normalized = Objects.requireNonNull(value, name).trim();
        if (normalized.isEmpty() || normalized.length() > 40) {
            throw new IllegalArgumentException(name + " must contain 1 to 40 characters");
        }
        return normalized;
    }

    private static float[] copyValues(float[] source) {
        Objects.requireNonNull(source, "values");
        if (source.length != 32) {
            throw new IllegalArgumentException("values must contain exactly 32 dimensions");
        }
        for (float value : source) {
            if (!Float.isFinite(value) || value < -1 || value > 1) {
                throw new IllegalArgumentException("vector values must be finite and between -1 and 1");
            }
        }
        return Arrays.copyOf(source, source.length);
    }

    private static BigDecimal[] copyConfidence(BigDecimal[] source) {
        Objects.requireNonNull(source, "confidenceValues");
        if (source.length != 32) {
            throw new IllegalArgumentException("confidenceValues must contain exactly 32 values");
        }
        for (BigDecimal value : source) {
            Objects.requireNonNull(value, "confidence value");
            if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("confidence values must be between 0 and 1");
            }
        }
        return Arrays.copyOf(source, source.length);
    }
}
