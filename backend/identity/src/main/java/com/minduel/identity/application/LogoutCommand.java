package com.minduel.identity.application;

import java.util.Objects;
import java.util.UUID;

public record LogoutCommand(UUID sessionId, String idempotencyKey) {
    public LogoutCommand {
        Objects.requireNonNull(sessionId);
        if (idempotencyKey == null || idempotencyKey.length() < 16 || idempotencyKey.length() > 128) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }
}
