package com.minduel.catalogue.domain;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Versioned 32-dimensional competition representation. */
public record CompetitionVector(UUID competitionVersionId, float[] values, String algorithmVersion) {
    public CompetitionVector {
        Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        Objects.requireNonNull(values, "values");
        if (values.length != 32) {
            throw new IllegalArgumentException("values must contain exactly 32 dimensions");
        }
        for (float value : values) {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("vector values must be finite");
            }
        }
        values = Arrays.copyOf(values, values.length);
        algorithmVersion =
                Objects.requireNonNull(algorithmVersion, "algorithmVersion").trim();
        if (algorithmVersion.isEmpty() || algorithmVersion.length() > 40) {
            throw new IllegalArgumentException("algorithmVersion must contain 1 to 40 characters");
        }
    }

    @Override
    public float[] values() {
        return Arrays.copyOf(values, values.length);
    }
}
