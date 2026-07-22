package com.minduel.catalogue.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal conceptual competition identity; API models remain separate. */
@Entity
@Table(name = "competition", schema = "minduel")
public class CompetitionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "stable_key", nullable = false, updatable = false, unique = true, length = 100)
    private String stableKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "retired_at")
    private Instant retiredAt;

    protected CompetitionEntity() {}

    public CompetitionEntity(UUID id, String stableKey, Instant createdAt, Instant retiredAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.stableKey = Objects.requireNonNull(stableKey, "stableKey");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.retiredAt = retiredAt;
    }

    public UUID getId() {
        return id;
    }

    public String getStableKey() {
        return stableKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRetiredAt() {
        return retiredAt;
    }
}
