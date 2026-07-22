package com.minduel.catalogue.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** Immutable weighted membership of a question version in a competition version. */
public record CompetitionQuestion(
        UUID competitionVersionId, UUID questionVersionId, BigDecimal weight) {
    public CompetitionQuestion {
        Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        Objects.requireNonNull(weight, "weight");
        if (weight.compareTo(BigDecimal.ZERO) < 0 || weight.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("weight must be between 0 and 1");
        }
    }
}
