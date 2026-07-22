package com.minduel.identity.application;

import java.util.Objects;
import java.util.UUID;

public record RefreshSessionCommand(String refreshToken, UUID deviceId, String idempotencyKey) {
    public RefreshSessionCommand {
        Objects.requireNonNull(deviceId);
        refreshToken = bounded(refreshToken, 4096, "refreshToken");
        idempotencyKey = bounded(idempotencyKey, 128, "idempotencyKey");
        if (idempotencyKey.length() < 16) throw new IllegalArgumentException("idempotencyKey is too short");
    }

    private static String bounded(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.length() > maximum) {
            throw new IllegalArgumentException(name + " is invalid");
        }
        return value;
    }
}
