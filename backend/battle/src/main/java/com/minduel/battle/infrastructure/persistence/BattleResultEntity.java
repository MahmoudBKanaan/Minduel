package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal immutable finalized result; never return this persistence entity from an API. */
@Entity
@Table(name = "battle_result", schema = "minduel")
public class BattleResultEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_id", nullable = false, updatable = false, unique = true)
    private UUID battleId;

    @Column(name = "outcome", nullable = false, updatable = false, length = 40)
    private String outcome;

    @Column(name = "finalised_at", nullable = false, updatable = false)
    private Instant finalisedAt;

    @Column(name = "rule_version", nullable = false, updatable = false, length = 40)
    private String ruleVersion;

    @Column(name = "account_a_raw", nullable = false, updatable = false)
    private short accountARaw;

    @Column(name = "account_b_raw", nullable = false, updatable = false)
    private short accountBRaw;

    @Column(name = "account_a_strikes", nullable = false, updatable = false)
    private short accountAStrikes;

    @Column(name = "account_b_strikes", nullable = false, updatable = false)
    private short accountBStrikes;

    @Column(name = "account_a_penalty", nullable = false, updatable = false)
    private short accountAPenalty;

    @Column(name = "account_b_penalty", nullable = false, updatable = false)
    private short accountBPenalty;

    @Column(name = "account_a_adjusted", nullable = false, updatable = false)
    private short accountAAdjusted;

    @Column(name = "account_b_adjusted", nullable = false, updatable = false)
    private short accountBAdjusted;

    @Column(name = "winner_account_id", updatable = false)
    private UUID winnerAccountId;

    protected BattleResultEntity() {}

    public BattleResultEntity(
            UUID id,
            UUID battleId,
            String outcome,
            Instant finalisedAt,
            String ruleVersion,
            short accountARaw,
            short accountBRaw,
            short accountAStrikes,
            short accountBStrikes,
            short accountAPenalty,
            short accountBPenalty,
            short accountAAdjusted,
            short accountBAdjusted,
            UUID winnerAccountId) {
        this.id = Objects.requireNonNull(id, "id");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.outcome = Objects.requireNonNull(outcome, "outcome");
        this.finalisedAt = Objects.requireNonNull(finalisedAt, "finalisedAt");
        this.ruleVersion = Objects.requireNonNull(ruleVersion, "ruleVersion");
        this.accountARaw = accountARaw;
        this.accountBRaw = accountBRaw;
        this.accountAStrikes = accountAStrikes;
        this.accountBStrikes = accountBStrikes;
        this.accountAPenalty = accountAPenalty;
        this.accountBPenalty = accountBPenalty;
        this.accountAAdjusted = accountAAdjusted;
        this.accountBAdjusted = accountBAdjusted;
        this.winnerAccountId = winnerAccountId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public String getOutcome() {
        return outcome;
    }

    public Instant getFinalisedAt() {
        return finalisedAt;
    }

    public String getRuleVersion() {
        return ruleVersion;
    }

    public short getAccountARaw() {
        return accountARaw;
    }

    public short getAccountBRaw() {
        return accountBRaw;
    }

    public short getAccountAStrikes() {
        return accountAStrikes;
    }

    public short getAccountBStrikes() {
        return accountBStrikes;
    }

    public short getAccountAPenalty() {
        return accountAPenalty;
    }

    public short getAccountBPenalty() {
        return accountBPenalty;
    }

    public short getAccountAAdjusted() {
        return accountAAdjusted;
    }

    public short getAccountBAdjusted() {
        return accountBAdjusted;
    }

    public UUID getWinnerAccountId() {
        return winnerAccountId;
    }
}
