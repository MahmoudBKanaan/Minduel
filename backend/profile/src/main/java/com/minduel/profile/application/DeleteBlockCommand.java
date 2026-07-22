package com.minduel.profile.application;

import java.util.Objects;
import java.util.UUID;

public record DeleteBlockCommand(UUID blockId, String idempotencyKey) {
    public DeleteBlockCommand {
        Objects.requireNonNull(blockId, "blockId");
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }
}
