package com.minduel.identity.application;

import java.util.Objects;
import java.util.UUID;

public record DeleteSessionCommand(UUID sessionId, String idempotencyKey) {
    public DeleteSessionCommand {
        Objects.requireNonNull(sessionId);
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }
}
