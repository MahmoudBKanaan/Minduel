package com.minduel.identity.application;

import java.util.Objects;
import java.util.UUID;

public record ProviderLoginCommand(
        Provider provider,
        String assertion,
        String nonce,
        UUID deviceId,
        String deviceName,
        Language language,
        String idempotencyKey) {
    public ProviderLoginCommand {
        Objects.requireNonNull(provider);
        Objects.requireNonNull(deviceId);
        Objects.requireNonNull(language);
        assertion = requireBounded(assertion, 16384, "assertion");
        nonce = requireBounded(nonce, 256, "nonce");
        deviceName = requireBounded(deviceName, 100, "deviceName");
        idempotencyKey = requireBounded(idempotencyKey, 128, "idempotencyKey");
        if (idempotencyKey.length() < 16) throw new IllegalArgumentException("idempotencyKey is too short");
    }

    private static String requireBounded(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.length() > maximum) {
            throw new IllegalArgumentException(name + " is invalid");
        }
        return value;
    }

    public enum Provider {
        GOOGLE,
        PASSKEY,
        LOCAL
    }

    public enum Language {
        en,
        ar
    }
}
