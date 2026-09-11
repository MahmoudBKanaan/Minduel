package com.minduel.administration.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Durable admin session. Only a SHA-256 token hash is stored. */
@Entity
@Table(name = "admin_session", schema = "minduel")
public class AdminSessionEntity {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "admin_identity_id", nullable = false, updatable = false)
    private AdminIdentityEntity identity;

    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    private String tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "inactivity_expires_at", nullable = false)
    private Instant inactivityExpiresAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "step_up_expires_at")
    private Instant stepUpExpiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected AdminSessionEntity() {}

    public AdminSessionEntity(
            UUID id,
            AdminIdentityEntity identity,
            String tokenHash,
            Instant createdAt,
            Instant inactivityExpiresAt,
            Instant expiresAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.lastSeenAt = createdAt;
        this.inactivityExpiresAt = Objects.requireNonNull(inactivityExpiresAt, "inactivityExpiresAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    public boolean isActive(Instant now) {
        return identity.isActive() && revokedAt == null && now.isBefore(inactivityExpiresAt) && now.isBefore(expiresAt);
    }

    public void touch(Instant now, Duration inactivityTimeout) {
        if (!isActive(now)) throw new IllegalStateException("admin session is inactive");
        lastSeenAt = now;
        Instant proposed = now.plus(inactivityTimeout);
        inactivityExpiresAt = proposed.isBefore(expiresAt) ? proposed : expiresAt;
    }

    public void establishStepUp(Instant now, Duration stepUpTtl) {
        if (!isActive(now)) throw new IllegalStateException("admin session is inactive");
        Instant proposed = now.plus(stepUpTtl);
        stepUpExpiresAt = proposed.isBefore(expiresAt) ? proposed : expiresAt;
    }

    public void revoke(Instant now) {
        if (revokedAt == null) revokedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public AdminIdentityEntity getIdentity() {
        return identity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getInactivityExpiresAt() {
        return inactivityExpiresAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getStepUpExpiresAt() {
        return stepUpExpiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
