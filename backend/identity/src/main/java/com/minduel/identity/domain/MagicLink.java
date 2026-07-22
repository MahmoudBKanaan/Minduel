package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record MagicLink(
        UUID id,
        byte[] emailLookupHash,
        byte[] emailCiphertext,
        byte[] tokenHash,
        Instant requestedAt,
        Instant expiresAt,
        Optional<Instant> redeemedAt,
        byte[] requestIpHash,
        String language) {
    public MagicLink {
        Objects.requireNonNull(id, "id");
        emailLookupHash = requireBytes(emailLookupHash, "emailLookupHash");
        emailCiphertext = requireBytes(emailCiphertext, "emailCiphertext");
        tokenHash = requireBytes(tokenHash, "tokenHash");
        Objects.requireNonNull(requestedAt, "requestedAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        redeemedAt = Objects.requireNonNull(redeemedAt, "redeemedAt");
        requestIpHash = requireBytes(requestIpHash, "requestIpHash");
        if (!"en".equals(language) && !"ar".equals(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        if (!expiresAt.isAfter(requestedAt)) {
            throw new IllegalArgumentException("expiresAt must be after requestedAt");
        }
    }

    @Override
    public byte[] emailLookupHash() {
        return copy(emailLookupHash);
    }

    @Override
    public byte[] emailCiphertext() {
        return copy(emailCiphertext);
    }

    @Override
    public byte[] tokenHash() {
        return copy(tokenHash);
    }

    @Override
    public byte[] requestIpHash() {
        return copy(requestIpHash);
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
