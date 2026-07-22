package com.minduel.identity.application;

import java.util.Objects;
import java.util.UUID;

public record MagicLinkRedeemCommand(
        String token, UUID deviceId, String deviceName, String idempotencyKey) {
    public MagicLinkRedeemCommand {
        Objects.requireNonNull(deviceId);
        token = bounded(token, 4096, "token");
        deviceName = bounded(deviceName, 100, "deviceName");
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
