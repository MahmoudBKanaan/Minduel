package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Signed contribution of one assessment item to one Affinity Vector dimension. */
public record ItemWeight(UUID assessmentItemId, short dimensionId, BigDecimal weight) {
    public ItemWeight {
        Objects.requireNonNull(assessmentItemId, "assessmentItemId");
        if (dimensionId < 1 || dimensionId > 32) {
            throw new IllegalArgumentException("dimensionId must be between 1 and 32");
        }
        Objects.requireNonNull(weight, "weight");
        if (weight.compareTo(BigDecimal.ONE.negate()) < 0 || weight.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("weight must be between -1 and 1");
        }
    }
}
