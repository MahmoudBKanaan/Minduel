package com.minduel.notification.application;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record RegisterPushTokenCommand(
        UUID deviceId, Provider provider, String token, String appVersion, String idempotencyKey) {
    public RegisterPushTokenCommand {
        if (deviceId == null
                || provider != Provider.FCM
                || token == null
                || token.isBlank()
                || token.getBytes(StandardCharsets.UTF_8).length > 4096
                || appVersion == null
                || appVersion.isBlank()
                || appVersion.length() > 64) {
            throw new IllegalArgumentException("Valid FCM device token and app version required");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }

    public enum Provider {
        FCM
    }
}
