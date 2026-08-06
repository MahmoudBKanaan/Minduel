package com.minduel.progression.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Idempotent, rule-versioned experience award for one battle participant. */
public record ExperienceAward(
        UUID id,
        UUID battleId,
        UUID accountId,
        BigDecimal amount,
        BigDecimal previousTotal,
        BigDecimal newTotal,
        String status,
        String ruleVersion,
        Instant createdAt,
        Instant appliedAt) {
    private static final Set<String> STATUSES = Set.of("PENDING", "APPLIED", "HELD", "REVERSED");

    public ExperienceAward {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(previousTotal, "previousTotal");
        Objects.requireNonNull(newTotal, "newTotal");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(ruleVersion, "ruleVersion");
        Objects.requireNonNull(createdAt, "createdAt");
        if (amount.compareTo(BigDecimal.ZERO) < 0 || amount.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("amount must be between 0 and 1");
        }
        if (newTotal.compareTo(previousTotal.add(amount)) != 0) {
            throw new IllegalArgumentException("newTotal must equal previousTotal plus amount");
        }
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("unsupported award status");
        }
        if (ruleVersion.isBlank() || ruleVersion.length() > 40) {
            throw new IllegalArgumentException("ruleVersion must contain 1..40 characters");
        }
        if (appliedAt != null && appliedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("appliedAt cannot precede createdAt");
        }
    }
}
