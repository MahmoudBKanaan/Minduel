package com.minduel.matchmaking.application;

import java.util.Objects;
import java.util.UUID;

public record JoinCompetitionQueueCommand(
        UUID competitionVersionId,
        Language language,
        String protocolVersion,
        boolean microphoneReady,
        NetworkClass networkClass,
        String idempotencyKey) {
    public JoinCompetitionQueueCommand {
        Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(networkClass, "networkClass");
        if (protocolVersion == null || protocolVersion.isBlank() || protocolVersion.length() > 64) {
            throw new IllegalArgumentException("protocolVersion is invalid");
        }
        if (!microphoneReady) {
            throw new IllegalArgumentException("microphone must be ready");
        }
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }

    public enum Language {
        en,
        ar
    }

    public enum NetworkClass {
        LOW,
        MEDIUM,
        HIGH
    }
}
