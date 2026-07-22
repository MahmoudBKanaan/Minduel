package com.minduel.privacy.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Restricted irreversible tombstone using only a one-way account hash. */
public record DeletionTombstone(
        UUID id,
        byte[] accountHash,
        UUID sourceRequestId,
        Instant createdAt,
        Instant expiresAt,
        String reason) {
    public DeletionTombstone {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(sourceRequestId, "sourceRequestId");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(reason, "reason");
        accountHash = requireHash(accountHash);
        if (reason.isBlank() || reason.length() > 40) {
            throw new IllegalArgumentException("reason must contain 1..40 characters");
        }
        if (expiresAt != null && expiresAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("expiresAt cannot precede createdAt");
        }
    }

    @Override
    public byte[] accountHash() {
        return Arrays.copyOf(accountHash, accountHash.length);
    }

    @Override
    public boolean equals(Object candidate) {
        if (this == candidate) {
            return true;
        }
        if (!(candidate instanceof DeletionTombstone other)) {
            return false;
        }
        return id.equals(other.id)
                && Arrays.equals(accountHash, other.accountHash)
                && sourceRequestId.equals(other.sourceRequestId)
                && createdAt.equals(other.createdAt)
                && Objects.equals(expiresAt, other.expiresAt)
                && reason.equals(other.reason);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(id, sourceRequestId, createdAt, expiresAt, reason);
        return 31 * result + Arrays.hashCode(accountHash);
    }

    private static byte[] requireHash(byte[] value) {
        byte[] required = Objects.requireNonNull(value, "accountHash");
        if (required.length < 16 || required.length > 64) {
            throw new IllegalArgumentException("accountHash must be 16..64 bytes");
        }
        return Arrays.copyOf(required, required.length);
    }
}
