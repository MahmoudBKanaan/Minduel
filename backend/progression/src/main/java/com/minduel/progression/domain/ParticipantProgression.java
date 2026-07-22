package com.minduel.progression.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Versioned participant progression aggregate. */
public record ParticipantProgression(
        UUID accountId, BigDecimal totalExperience, short titleIndex, long version, Instant updatedAt) {
    public ParticipantProgression {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(totalExperience, "totalExperience");
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (totalExperience.compareTo(BigDecimal.ZERO) < 0
                || totalExperience.compareTo(new BigDecimal("1000.00")) > 0) {
            throw new IllegalArgumentException("totalExperience must be between 0 and 1000");
        }
        if (titleIndex < 0 || titleIndex > 9) {
            throw new IllegalArgumentException("titleIndex must be between 0 and 9");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version cannot be negative");
        }
    }
}
