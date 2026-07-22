package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Authenticated session with refresh-token family rotation, device binding, expiry, revocation and
 * reuse detection (KB identity / session security).
 */
public record Session(
        UUID id,
        UUID accountId,
        UUID deviceId,
        UUID tokenFamilyId,
        byte[] refreshTokenHash,
        Optional<byte[]> previousHash,
        Instant issuedAt,
        Instant expiresAt,
        Optional<Instant> rotatedAt,
        Optional<Instant> revokedAt,
        Optional<Instant> reuseDetectedAt) {
    public Session {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(deviceId, "deviceId");
        Objects.requireNonNull(tokenFamilyId, "tokenFamilyId");
        refreshTokenHash = requireBytes(refreshTokenHash, "refreshTokenHash");
        previousHash = Objects.requireNonNull(previousHash, "previousHash").map(Session::copy);
        Objects.requireNonNull(issuedAt, "issuedAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        rotatedAt = Objects.requireNonNull(rotatedAt, "rotatedAt");
        revokedAt = Objects.requireNonNull(revokedAt, "revokedAt");
        reuseDetectedAt = Objects.requireNonNull(reuseDetectedAt, "reuseDetectedAt");
        if (!expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("expiresAt must be after issuedAt");
        }
    }

    /** Issues a new session bound to account + device in a new token family. */
    public static Session issue(
            UUID id,
            UUID accountId,
            UUID deviceId,
            UUID tokenFamilyId,
            byte[] refreshTokenHash,
            Instant issuedAt,
            Instant expiresAt) {
        return new Session(
                id,
                accountId,
                deviceId,
                tokenFamilyId,
                refreshTokenHash,
                Optional.empty(),
                issuedAt,
                expiresAt,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    public boolean isRevoked() {
        return revokedAt.isPresent();
    }

    public boolean isReuseDetected() {
        return reuseDetectedAt.isPresent();
    }

    public boolean isExpired(Instant now) {
        Objects.requireNonNull(now, "now");
        return !now.isBefore(expiresAt);
    }

    public boolean isActive(Instant now) {
        return !isRevoked() && !isReuseDetected() && !isExpired(now);
    }

    public boolean isBoundToDevice(UUID candidateDeviceId) {
        return deviceId.equals(candidateDeviceId);
    }

    public boolean isBoundToAccount(UUID candidateAccountId) {
        return accountId.equals(candidateAccountId);
    }

    public boolean belongsToFamily(UUID familyId) {
        return tokenFamilyId.equals(familyId);
    }

    public boolean matchesCurrentRefreshHash(byte[] presentedHash) {
        return MessageDigestEquals.constantTimeEquals(refreshTokenHash, presentedHash);
    }

    public boolean matchesPreviousRefreshHash(byte[] presentedHash) {
        return previousHash
                .map(prev -> MessageDigestEquals.constantTimeEquals(prev, presentedHash))
                .orElse(false);
    }

    /**
     * Rotates to a new refresh-token hash within the same token family. Requires an active session
     * and a matching current hash (caller supplies presented hash for verification).
     */
    public Session rotate(
            byte[] presentedCurrentHash, byte[] nextRefreshHash, Instant rotatedAt, Instant nextExpiry) {
        Objects.requireNonNull(rotatedAt, "rotatedAt");
        Objects.requireNonNull(nextExpiry, "nextExpiry");
        if (!isActive(rotatedAt)) {
            throw new IllegalStateException("cannot rotate inactive session");
        }
        if (!matchesCurrentRefreshHash(presentedCurrentHash)) {
            throw new IllegalStateException("refresh token hash mismatch");
        }
        byte[] next = requireBytes(nextRefreshHash, "nextRefreshHash");
        if (!nextExpiry.isAfter(rotatedAt)) {
            throw new IllegalArgumentException("nextExpiry must be after rotatedAt");
        }
        return new Session(
                id,
                accountId,
                deviceId,
                tokenFamilyId,
                next,
                Optional.of(copy(refreshTokenHash)),
                issuedAt,
                nextExpiry,
                Optional.of(rotatedAt),
                Optional.empty(),
                Optional.empty());
    }

    public Session revoke(Instant revokedAt) {
        Objects.requireNonNull(revokedAt, "revokedAt");
        if (isRevoked()) {
            return this;
        }
        return new Session(
                id,
                accountId,
                deviceId,
                tokenFamilyId,
                refreshTokenHash,
                previousHash,
                issuedAt,
                expiresAt,
                rotatedAt,
                Optional.of(revokedAt),
                reuseDetectedAt);
    }

    /**
     * Marks refresh-token reuse (presentation of a previous hash after rotation). Revokes the
     * session family member for safety.
     */
    public Session markReuseDetected(Instant detectedAt) {
        Objects.requireNonNull(detectedAt, "detectedAt");
        if (isReuseDetected()) {
            return this;
        }
        return new Session(
                id,
                accountId,
                deviceId,
                tokenFamilyId,
                refreshTokenHash,
                previousHash,
                issuedAt,
                expiresAt,
                rotatedAt,
                revokedAt.or(() -> Optional.of(detectedAt)),
                Optional.of(detectedAt));
    }

    /**
     * Detects reuse when a client presents a hash that matches {@link #previousHash()} rather than
     * the current hash (classic refresh-token reuse signal).
     */
    public boolean indicatesRefreshReuse(byte[] presentedHash) {
        if (matchesCurrentRefreshHash(presentedHash)) {
            return false;
        }
        return matchesPreviousRefreshHash(presentedHash);
    }

    @Override
    public byte[] refreshTokenHash() {
        return copy(refreshTokenHash);
    }

    @Override
    public Optional<byte[]> previousHash() {
        return previousHash.map(Session::copy);
    }

    private static byte[] requireBytes(byte[] value, String name) {
        byte[] required = Objects.requireNonNull(value, name);
        if (required.length == 0) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        return copy(required);
    }

    private static byte[] copy(byte[] value) {
        return Arrays.copyOf(value, value.length);
    }

    /** Constant-time byte array equality without depending on common module. */
    static final class MessageDigestEquals {
        private MessageDigestEquals() {}

        static boolean constantTimeEquals(byte[] a, byte[] b) {
            if (a == null || b == null) {
                return a == b;
            }
            if (a.length != b.length) {
                return false;
            }
            int result = 0;
            for (int i = 0; i < a.length; i++) {
                result |= a[i] ^ b[i];
            }
            return result == 0;
        }
    }
}
