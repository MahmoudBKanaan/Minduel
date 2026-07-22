package com.minduel.audit.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Transactional outbox event with redacted payload content only. */
public record OutboxEvent(
        UUID id,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        Map<String, Object> payloadJson,
        Instant createdAt,
        Instant availableAt,
        Instant publishedAt,
        int attempts,
        String lastErrorCode) {
    public OutboxEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(aggregateType, "aggregateType");
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(availableAt, "availableAt");
        payloadJson = Map.copyOf(Objects.requireNonNull(payloadJson, "payloadJson"));
        if (aggregateType.isBlank() || aggregateType.length() > 80) {
            throw new IllegalArgumentException("aggregateType must contain 1..80 characters");
        }
        if (eventType.isBlank() || eventType.length() > 100) {
            throw new IllegalArgumentException("eventType must contain 1..100 characters");
        }
        if (availableAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("availableAt cannot precede createdAt");
        }
        if (publishedAt != null && publishedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("publishedAt cannot precede createdAt");
        }
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts must be nonnegative");
        }
        if (lastErrorCode != null && (lastErrorCode.isBlank() || lastErrorCode.length() > 80)) {
            throw new IllegalArgumentException("lastErrorCode must contain 1..80 characters");
        }
    }

    @Override
    public Map<String, Object> payloadJson() {
        return new LinkedHashMap<>(payloadJson);
    }
}
