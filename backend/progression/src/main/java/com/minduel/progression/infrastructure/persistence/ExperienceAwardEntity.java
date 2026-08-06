package com.minduel.progression.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal experience-award ledger row; never return this persistence entity from an API. */
@Entity
@Table(name = "experience_award", schema = "minduel")
public class ExperienceAwardEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "amount", nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal amount;

    @Column(name = "previous_total", nullable = false, updatable = false, precision = 7, scale = 2)
    private BigDecimal previousTotal;

    @Column(name = "new_total", nullable = false, updatable = false, precision = 7, scale = 2)
    private BigDecimal newTotal;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "rule_version", nullable = false, updatable = false, length = 40)
    private String ruleVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "applied_at")
    private Instant appliedAt;

    protected ExperienceAwardEntity() {}

    public ExperienceAwardEntity(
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
        this.id = Objects.requireNonNull(id, "id");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.amount = Objects.requireNonNull(amount, "amount");
        this.previousTotal = Objects.requireNonNull(previousTotal, "previousTotal");
        this.newTotal = Objects.requireNonNull(newTotal, "newTotal");
        this.status = Objects.requireNonNull(status, "status");
        this.ruleVersion = Objects.requireNonNull(ruleVersion, "ruleVersion");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.appliedAt = appliedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getPreviousTotal() {
        return previousTotal;
    }

    public BigDecimal getNewTotal() {
        return newTotal;
    }

    public String getStatus() {
        return status;
    }

    public String getRuleVersion() {
        return ruleVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }
}
