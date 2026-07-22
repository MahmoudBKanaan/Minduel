package com.minduel.audit.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Append-only privileged audit event; never mutated after insert. */
public record AuditEvent(
        UUID id,
        String actorType,
        UUID actorId,
        String action,
        String objectType,
        UUID objectId,
        String purpose,
        String outcome,
        UUID correlationId,
        Map<String, Object> metadata,
        Instant occurredAt) {
    private static final Set<String> ACTOR_TYPES =
            Set.of("PARTICIPANT", "STAFF", "SYSTEM", "PROCESSOR", "ANONYMOUS");
    private static final Set<String> OUTCOMES = Set.of("SUCCESS", "FAILURE", "DENIED", "PARTIAL");

    public AuditEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(actorType, "actorType");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(objectType, "objectType");
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(correlationId, "correlationId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        metadata = Map.copyOf(Objects.requireNonNull(metadata, "metadata"));
        if (!ACTOR_TYPES.contains(actorType)) {
            throw new IllegalArgumentException("unsupported actor type");
        }
        if (action.isBlank() || action.length() > 100) {
            throw new IllegalArgumentException("action must contain 1..100 characters");
        }
        if (objectType.isBlank() || objectType.length() > 80) {
            throw new IllegalArgumentException("objectType must contain 1..80 characters");
        }
        if (purpose.isBlank() || purpose.length() > 100) {
            throw new IllegalArgumentException("purpose must contain 1..100 characters");
        }
        if (!OUTCOMES.contains(outcome)) {
            throw new IllegalArgumentException("unsupported outcome");
        }
    }

    @Override
    public Map<String, Object> metadata() {
        return new LinkedHashMap<>(metadata);
    }
}
