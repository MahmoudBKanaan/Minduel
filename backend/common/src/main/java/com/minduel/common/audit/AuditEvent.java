package com.minduel.common.audit;

import com.minduel.common.id.UuidV7;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Append-only audit event for privileged reads/writes and material rule/config changes. Payload is
 * allow-listed metadata only (no secrets).
 */
public final class AuditEvent {
    public static final Set<String> SAFE_ATTRIBUTE_KEYS = Set.of(
            "resource",
            "resourceId",
            "action",
            "outcome",
            "field",
            "configKey",
            "configVersion",
            "ruleId",
            "reasonCode",
            "actorRole");

    private final UUID id;
    private final Instant occurredAt;
    private final UUID correlationId;
    private final UUID actorAccountId;
    private final String action;
    private final String resourceType;
    private final String resourceId;
    private final Map<String, String> attributes;

    public AuditEvent(
            UUID id,
            Instant occurredAt,
            UUID correlationId,
            UUID actorAccountId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, String> attributes) {
        this.id = Objects.requireNonNull(id, "id");
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        this.correlationId = Objects.requireNonNull(correlationId, "correlationId");
        this.actorAccountId = actorAccountId; // may be null for system
        this.action = requireToken(action, "action", 80);
        this.resourceType = requireToken(resourceType, "resourceType", 80);
        this.resourceId = resourceId == null ? null : requireToken(resourceId, "resourceId", 128);
        this.attributes = sanitize(attributes);
    }

    public static AuditEvent privileged(
            Instant occurredAt,
            UUID correlationId,
            UUID actorAccountId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, String> attributes) {
        return new AuditEvent(
                UuidV7.newId(),
                occurredAt,
                correlationId,
                actorAccountId,
                action,
                resourceType,
                resourceId,
                attributes);
    }

    public UUID id() {
        return id;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public UUID actorAccountId() {
        return actorAccountId;
    }

    public String action() {
        return action;
    }

    public String resourceType() {
        return resourceType;
    }

    public String resourceId() {
        return resourceId;
    }

    public Map<String, String> attributes() {
        return Map.copyOf(attributes);
    }

    private static Map<String, String> sanitize(Map<String, String> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return Map.of();
        }
        Map<String, String> copy = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : attributes.entrySet()) {
            if (e.getKey() == null || !SAFE_ATTRIBUTE_KEYS.contains(e.getKey())) {
                continue;
            }
            if (e.getValue() == null || e.getValue().isBlank() || e.getValue().length() > 256) {
                continue;
            }
            String lower = e.getValue().toLowerCase(Locale.ROOT);
            if (lower.contains("password") || lower.contains("token") || lower.contains("@")) {
                continue;
            }
            copy.put(e.getKey(), e.getValue().trim());
        }
        return Collections.unmodifiableMap(copy);
    }

    private static String requireToken(String value, String name, int max) {
        Objects.requireNonNull(value, name);
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > max) {
            throw new IllegalArgumentException(name + " must be 1.." + max + " characters");
        }
        return trimmed;
    }
}
