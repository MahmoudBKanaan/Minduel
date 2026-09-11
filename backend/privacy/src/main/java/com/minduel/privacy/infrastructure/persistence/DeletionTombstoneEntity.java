package com.minduel.privacy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Restricted irreversible deletion tombstone with hashed account identity only; never return this
 * entity from an API.
 */
@Entity
@Table(name = "deletion_tombstone", schema = "minduel")
public class DeletionTombstoneEntity implements Persistable<UUID> {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_hash", nullable = false, updatable = false)
    private byte[] accountHash;

    @Column(name = "source_request_id", nullable = false, updatable = false)
    private UUID sourceRequestId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "reason", nullable = false, updatable = false, length = 40)
    private String reason;

    protected DeletionTombstoneEntity() {}

    public DeletionTombstoneEntity(
            UUID id, byte[] accountHash, UUID sourceRequestId, Instant createdAt, Instant expiresAt, String reason) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountHash = requireHash(accountHash);
        this.sourceRequestId = Objects.requireNonNull(sourceRequestId, "sourceRequestId");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = expiresAt;
        this.reason = Objects.requireNonNull(reason, "reason");
        if (reason.isBlank() || reason.length() > 40) {
            throw new IllegalArgumentException("reason must contain 1..40 characters");
        }
        if (expiresAt != null && expiresAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("expiresAt cannot precede createdAt");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    /**
     * Tombstones are create-only. Assigned UUIDs must use persist so concurrent
     * duplicate identity is rejected by the primary key instead of being merged.
     */
    @Override
    public boolean isNew() {
        return true;
    }

    public byte[] getAccountHash() {
        return Arrays.copyOf(accountHash, accountHash.length);
    }

    public UUID getSourceRequestId() {
        return sourceRequestId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getReason() {
        return reason;
    }

    private static byte[] requireHash(byte[] value) {
        byte[] required = Objects.requireNonNull(value, "accountHash");
        if (required.length < 16 || required.length > 64) {
            throw new IllegalArgumentException("accountHash must be 16..64 bytes");
        }
        return Arrays.copyOf(required, required.length);
    }
}
