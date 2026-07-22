package com.minduel.matchmaking.application;

public record CancelQueueCommand(String idempotencyKey) {
    public CancelQueueCommand {
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$"))
            throw new IllegalArgumentException("idempotencyKey is invalid");
    }
}
