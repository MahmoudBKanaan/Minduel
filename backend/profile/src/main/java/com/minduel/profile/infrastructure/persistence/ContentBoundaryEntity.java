package com.minduel.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Private participant safety preference; API responses use dedicated boundary contracts. */
@Entity
@Table(name = "content_boundary", schema = "minduel")
public class ContentBoundaryEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "boundary_code", nullable = false, updatable = false, length = 60)
    private String boundaryCode;

    @Column(name = "excluded", nullable = false)
    private boolean excluded;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ContentBoundaryEntity() {}

    public ContentBoundaryEntity(
            UUID id, UUID accountId, String boundaryCode, boolean excluded, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.boundaryCode = Objects.requireNonNull(boundaryCode, "boundaryCode");
        this.excluded = excluded;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getBoundaryCode() {
        return boundaryCode;
    }

    public boolean isExcluded() {
        return excluded;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
