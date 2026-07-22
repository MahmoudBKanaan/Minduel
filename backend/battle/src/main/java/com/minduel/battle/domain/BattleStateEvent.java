package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable, recipient-safe authoritative event persisted for replay and audit. */
public record BattleStateEvent(
        UUID id,
        UUID battleId,
        long sequence,
        String eventType,
        String payloadJson,
        Instant occurredAt,
        UUID correlationId) {
    public BattleStateEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(payloadJson, "payloadJson");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(correlationId, "correlationId");
        if (sequence < 0) {
            throw new IllegalArgumentException("sequence cannot be negative");
        }
        if (eventType.isBlank() || eventType.length() > 80) {
            throw new IllegalArgumentException("eventType must contain 1..80 characters");
        }
        if (!payloadJson.stripLeading().startsWith("{")) {
            throw new IllegalArgumentException("payloadJson must be a JSON object");
        }
    }
}
