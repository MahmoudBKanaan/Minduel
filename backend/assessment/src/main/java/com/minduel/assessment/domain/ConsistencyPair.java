package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Version-owned relationship used to evaluate assessment-response consistency. */
public record ConsistencyPair(
        UUID id,
        UUID assessmentVersionId,
        UUID firstItemId,
        UUID secondItemId,
        String relation,
        BigDecimal weight) {
    public ConsistencyPair {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        Objects.requireNonNull(firstItemId, "firstItemId");
        Objects.requireNonNull(secondItemId, "secondItemId");
        if (firstItemId.equals(secondItemId)) {
            throw new IllegalArgumentException("consistency-pair items must differ");
        }
        relation = Objects.requireNonNull(relation, "relation").trim();
        if (!relation.equals("SAME") && !relation.equals("OPPOSED")) {
            throw new IllegalArgumentException("relation must be SAME or OPPOSED");
        }
        Objects.requireNonNull(weight, "weight");
        if (weight.compareTo(BigDecimal.ZERO) < 0 || weight.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("weight must be between 0 and 1");
        }
    }
}
