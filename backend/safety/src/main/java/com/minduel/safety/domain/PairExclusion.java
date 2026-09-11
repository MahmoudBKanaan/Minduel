package com.minduel.safety.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Canonical ordered account-pair exclusion used to prevent rematching. */
public record PairExclusion(
        UUID id,
        UUID accountLow,
        UUID accountHigh,
        UUID sourceCaseId,
        boolean active,
        Instant createdAt,
        Instant expiresAt) {
    public PairExclusion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountLow, "accountLow");
        Objects.requireNonNull(accountHigh, "accountHigh");
        Objects.requireNonNull(sourceCaseId, "sourceCaseId");
        Objects.requireNonNull(createdAt, "createdAt");
        if (accountLow.toString().compareTo(accountHigh.toString()) >= 0) {
            throw new IllegalArgumentException("account pair must be canonically ordered low < high");
        }
        if (expiresAt != null && expiresAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("expiresAt cannot precede createdAt");
        }
    }

    public static PairExclusion ordered(
            UUID id,
            UUID accountA,
            UUID accountB,
            UUID sourceCaseId,
            boolean active,
            Instant createdAt,
            Instant expiresAt) {
        Objects.requireNonNull(accountA, "accountA");
        Objects.requireNonNull(accountB, "accountB");
        if (accountA.equals(accountB)) {
            throw new IllegalArgumentException("pair accounts must differ");
        }
        UUID low = accountA.toString().compareTo(accountB.toString()) < 0 ? accountA : accountB;
        UUID high = accountA.toString().compareTo(accountB.toString()) < 0 ? accountB : accountA;
        return new PairExclusion(id, low, high, sourceCaseId, active, createdAt, expiresAt);
    }
}
