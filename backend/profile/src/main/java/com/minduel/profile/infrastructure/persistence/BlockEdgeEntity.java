package com.minduel.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Private directional block state; API responses use dedicated boundary records. */
@Entity
@Table(name = "block_edge", schema = "minduel")
public class BlockEdgeEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "blocker_account_id", nullable = false, updatable = false)
    private UUID blockerAccountId;

    @Column(name = "blocked_account_id", nullable = false, updatable = false)
    private UUID blockedAccountId;

    @Column(name = "context_type", nullable = false, updatable = false, length = 20)
    private String contextType;

    @Column(name = "context_id", updatable = false)
    private UUID contextId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    protected BlockEdgeEntity() {}

    public BlockEdgeEntity(
            UUID id,
            UUID blockerAccountId,
            UUID blockedAccountId,
            String contextType,
            UUID contextId,
            Instant createdAt,
            Instant removedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.blockerAccountId = Objects.requireNonNull(blockerAccountId, "blockerAccountId");
        this.blockedAccountId = Objects.requireNonNull(blockedAccountId, "blockedAccountId");
        this.contextType = Objects.requireNonNull(contextType, "contextType");
        this.contextId = contextId;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.removedAt = removedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBlockerAccountId() {
        return blockerAccountId;
    }

    public UUID getBlockedAccountId() {
        return blockedAccountId;
    }

    public String getContextType() {
        return contextType;
    }

    public UUID getContextId() {
        return contextId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRemovedAt() {
        return removedAt;
    }
}
