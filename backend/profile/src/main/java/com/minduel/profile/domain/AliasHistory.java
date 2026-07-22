package com.minduel.profile.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Encrypted, restricted-retention record of an alias change. */
public record AliasHistory(
        UUID id,
        UUID accountId,
        byte[] aliasCiphertext,
        byte[] aliasLookupHash,
        Instant changedAt,
        String reason) {
    public AliasHistory {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        aliasCiphertext = copyRequired(aliasCiphertext, "aliasCiphertext");
        aliasLookupHash = copyRequired(aliasLookupHash, "aliasLookupHash");
        Objects.requireNonNull(changedAt, "changedAt");
        reason = Objects.requireNonNull(reason, "reason").trim();
        if (reason.isEmpty() || reason.length() > 40) {
            throw new IllegalArgumentException("reason must contain 1 to 40 characters");
        }
    }

    @Override
    public byte[] aliasCiphertext() {
        return Arrays.copyOf(aliasCiphertext, aliasCiphertext.length);
    }

    @Override
    public byte[] aliasLookupHash() {
        return Arrays.copyOf(aliasLookupHash, aliasLookupHash.length);
    }

    private static byte[] copyRequired(byte[] value, String name) {
        Objects.requireNonNull(value, name);
        if (value.length == 0) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        return Arrays.copyOf(value, value.length);
    }
}
