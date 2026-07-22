package com.minduel.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Session persistence model containing token hashes only; never expose it through an API. */
@Entity
@Table(name = "session", schema = "minduel")
public class SessionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "device_id", nullable = false, updatable = false)
    private UUID deviceId;

    @Column(name = "token_family_id", nullable = false, updatable = false)
    private UUID tokenFamilyId;

    @Column(name = "refresh_token_hash", nullable = false)
    private byte[] refreshTokenHash;

    @Column(name = "previous_hash")
    private byte[] previousHash;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "rotated_at")
    private Instant rotatedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "reuse_detected_at")
    private Instant reuseDetectedAt;

    protected SessionEntity() {}

    public SessionEntity(
            UUID id,
            UUID accountId,
            UUID deviceId,
            UUID tokenFamilyId,
            byte[] refreshTokenHash,
            Instant issuedAt,
            Instant expiresAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId");
        this.tokenFamilyId = Objects.requireNonNull(tokenFamilyId, "tokenFamilyId");
        this.refreshTokenHash = requireBytes(refreshTokenHash, "refreshTokenHash");
        this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("expiresAt must be after issuedAt");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public UUID getTokenFamilyId() {
        return tokenFamilyId;
    }

    public byte[] getRefreshTokenHash() {
        return copy(refreshTokenHash);
    }

    public byte[] getPreviousHash() {
        return copy(previousHash);
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRotatedAt() {
        return rotatedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getReuseDetectedAt() {
        return reuseDetectedAt;
    }

    public void rotate(byte[] nextHash, Instant at, Instant nextExpiry) {
        previousHash = copy(refreshTokenHash);
        refreshTokenHash = requireBytes(nextHash, "nextHash");
        rotatedAt = requireAtOrAfterIssue(at, "rotatedAt");
        if (!Objects.requireNonNull(nextExpiry, "nextExpiry").isAfter(at)) {
            throw new IllegalArgumentException("nextExpiry must be after rotation");
        }
        expiresAt = nextExpiry;
    }

    public void revoke(Instant at) {
        revokedAt = requireAtOrAfterIssue(at, "revokedAt");
    }

    public void markReuseDetected(Instant at) {
        reuseDetectedAt = requireAtOrAfterIssue(at, "reuseDetectedAt");
    }

    private Instant requireAtOrAfterIssue(Instant value, String name) {
        Instant required = Objects.requireNonNull(value, name);
        if (required.isBefore(issuedAt)) {
            throw new IllegalArgumentException(name + " must not precede issuedAt");
        }
        return required;
    }

    private static byte[] requireBytes(byte[] value, String name) {
        byte[] required = Objects.requireNonNull(value, name);
        if (required.length == 0) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        return copy(required);
    }

    private static byte[] copy(byte[] value) {
        return value == null ? null : Arrays.copyOf(value, value.length);
    }
}
