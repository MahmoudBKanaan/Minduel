package com.minduel.notification.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Encrypted push credential; plaintext tokens are never persisted or logged. */
public record PushToken(
        UUID id,
        UUID accountId,
        UUID deviceId,
        String provider,
        byte[] tokenCiphertext,
        byte[] tokenLookupHash,
        String appVersion,
        Instant createdAt,
        Instant lastUsedAt,
        Instant invalidatedAt) {
    private static final Set<String> PROVIDERS = Set.of("FCM");

    public PushToken {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(deviceId, "deviceId");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(appVersion, "appVersion");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(lastUsedAt, "lastUsedAt");
        tokenCiphertext = requireBytes(tokenCiphertext, "tokenCiphertext");
        tokenLookupHash = requireBytes(tokenLookupHash, "tokenLookupHash");
        if (!PROVIDERS.contains(provider)) {
            throw new IllegalArgumentException("unsupported push provider");
        }
        if (appVersion.isBlank() || appVersion.length() > 40) {
            throw new IllegalArgumentException("appVersion must contain 1..40 characters");
        }
        if (lastUsedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("lastUsedAt cannot precede createdAt");
        }
        if (invalidatedAt != null && invalidatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("invalidatedAt cannot precede createdAt");
        }
    }

    @Override
    public byte[] tokenCiphertext() {
        return copy(tokenCiphertext);
    }

    @Override
    public byte[] tokenLookupHash() {
        return copy(tokenLookupHash);
    }

    @Override
    public boolean equals(Object candidate) {
        if (this == candidate) {
            return true;
        }
        if (!(candidate instanceof PushToken other)) {
            return false;
        }
        return id.equals(other.id)
                && accountId.equals(other.accountId)
                && deviceId.equals(other.deviceId)
                && provider.equals(other.provider)
                && Arrays.equals(tokenCiphertext, other.tokenCiphertext)
                && Arrays.equals(tokenLookupHash, other.tokenLookupHash)
                && appVersion.equals(other.appVersion)
                && createdAt.equals(other.createdAt)
                && lastUsedAt.equals(other.lastUsedAt)
                && Objects.equals(invalidatedAt, other.invalidatedAt);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(
                id, accountId, deviceId, provider, appVersion, createdAt, lastUsedAt, invalidatedAt);
        result = 31 * result + Arrays.hashCode(tokenCiphertext);
        return 31 * result + Arrays.hashCode(tokenLookupHash);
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
}
