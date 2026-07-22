package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.domain.AccountStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Persistence-only representation. API boundaries must map to contract records. */
@Entity
@Table(name = "account", schema = "minduel")
public class AccountEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deletion_requested_at")
    private Instant deletionRequestedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected AccountEntity() {}

    public AccountEntity(UUID id, AccountStatus status, Instant createdAt, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.status = Objects.requireNonNull(status, "status").name();
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public UUID getId() {
        return id;
    }

    public AccountStatus getStatus() {
        return AccountStatus.valueOf(status);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletionRequestedAt() {
        return deletionRequestedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public long getVersion() {
        return version;
    }

    public void setStatus(AccountStatus status) {
        this.status = Objects.requireNonNull(status, "status").name();
    }

    public void requestDeletion(Instant requestedAt) {
        deletionRequestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
        status = AccountStatus.DELETION_PENDING.name();
    }

    public void markDeleted(Instant at) {
        deletedAt = Objects.requireNonNull(at, "at");
        status = AccountStatus.DELETED.name();
    }

    void synchronize(
            AccountStatus status,
            Instant updatedAt,
            Instant deletionRequestedAt,
            Instant deletedAt) {
        this.status = Objects.requireNonNull(status, "status").name();
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.deletionRequestedAt = deletionRequestedAt;
        this.deletedAt = deletedAt;
    }
}
