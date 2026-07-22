package com.minduel.catalogue.domain;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Matching target represented by 32 values or an explicitly approved neutral state. */
public record QuestionAffinityTarget(UUID questionVersionId, float[] values, boolean neutral, String algorithmVersion) {
    public QuestionAffinityTarget {
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        if (neutral && values != null) {
            throw new IllegalArgumentException("neutral target must not contain vector values");
        }
        if (!neutral && (values == null || values.length != 32)) {
            throw new IllegalArgumentException("non-neutral target requires exactly 32 values");
        }
        if (values != null) {
            for (float value : values) {
                if (!Float.isFinite(value)) {
                    throw new IllegalArgumentException("target values must be finite");
                }
            }
            values = Arrays.copyOf(values, values.length);
        }
        algorithmVersion =
                Objects.requireNonNull(algorithmVersion, "algorithmVersion").trim();
        if (algorithmVersion.isEmpty() || algorithmVersion.length() > 40) {
            throw new IllegalArgumentException("algorithmVersion must contain 1 to 40 characters");
        }
    }

    @Override
    public float[] values() {
        return values == null ? null : Arrays.copyOf(values, values.length);
    }
}
