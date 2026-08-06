package com.minduel.safety.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal canonical account-pair exclusion; never return this entity from an API. */
@Entity
@Table(name = "pair_exclusion", schema = "minduel")
public class PairExclusionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_low", nullable = false, updatable = false)
    private UUID accountLow;

    @Column(name = "account_high", nullable = false, updatable = false)
    private UUID accountHigh;

    @Column(name = "source_case_id", nullable = false, updatable = false)
    private UUID sourceCaseId;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    protected PairExclusionEntity() {}

    public PairExclusionEntity(
            UUID id,
            UUID accountLow,
            UUID accountHigh,
            UUID sourceCaseId,
            boolean active,
            Instant createdAt,
            Instant expiresAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountLow = Objects.requireNonNull(accountLow, "accountLow");
        this.accountHigh = Objects.requireNonNull(accountHigh, "accountHigh");
        this.sourceCaseId = Objects.requireNonNull(sourceCaseId, "sourceCaseId");
        this.active = active;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountLow() {
        return accountLow;
    }

    public UUID getAccountHigh() {
        return accountHigh;
    }

    public UUID getSourceCaseId() {
        return sourceCaseId;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
