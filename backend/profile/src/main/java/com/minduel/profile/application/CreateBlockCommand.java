package com.minduel.profile.application;

import java.util.Objects;
import java.util.UUID;

public record CreateBlockCommand(
        UUID targetParticipantId, ContextType contextType, UUID contextId, String idempotencyKey) {
    public CreateBlockCommand {
        Objects.requireNonNull(targetParticipantId, "targetParticipantId");
        Objects.requireNonNull(contextType, "contextType");
        Objects.requireNonNull(contextId, "contextId");
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }

    public enum ContextType {
        BATTLE,
        REPORT,
        HISTORY
    }
}
