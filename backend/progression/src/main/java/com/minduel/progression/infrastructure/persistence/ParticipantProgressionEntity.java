package com.minduel.progression.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal progression aggregate row; never return this persistence entity from an API. */
@Entity
@Table(name = "participant_progression", schema = "minduel")
public class ParticipantProgressionEntity {
    @Id
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "total_experience", nullable = false, precision = 7, scale = 2)
    private BigDecimal totalExperience;

    @Column(name = "title_index", nullable = false)
    private short titleIndex;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ParticipantProgressionEntity() {}

    public ParticipantProgressionEntity(
            UUID accountId, BigDecimal totalExperience, short titleIndex, long version, Instant updatedAt) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.totalExperience = Objects.requireNonNull(totalExperience, "totalExperience");
        this.titleIndex = titleIndex;
        this.version = version;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public UUID getAccountId() {
        return accountId;
    }

    public BigDecimal getTotalExperience() {
        return totalExperience;
    }

    public short getTitleIndex() {
        return titleIndex;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
