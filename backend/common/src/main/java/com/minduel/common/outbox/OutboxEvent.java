package com.minduel.common.outbox;

import com.minduel.common.id.UuidV7;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable transactional outbox event: aggregate identity, type, schema version, safe payload and
 * availability time. Payloads must pass the prohibited-field scanner and size bound before enqueue.
 */
public final class OutboxEvent {
    public static final int MAX_PAYLOAD_BYTES = 16_384;
    public static final int MAX_AGGREGATE_TYPE_LENGTH = 80;
    public static final int MAX_EVENT_TYPE_LENGTH = 100;

    /** Field names that must never appear in outbox payloads (case-insensitive, nested keys). */
    public static final Set<String> PROHIBITED_PAYLOAD_FIELDS = Set.of(
            "password",
            "token",
            "accesstoken",
            "refreshtoken",
            "authorization",
            "email",
            "phonenumber",
            "ssn",
            "rawvector",
            "affinityvector",
            "recording",
            "audiobytes",
            "privatekey",
            "secret");

    private final UUID id;
    private final String aggregateType;
    private final UUID aggregateId;
    private final String eventType;
    private final int schemaVersion;
    private final Map<String, Object> safePayload;
    private final Instant createdAt;
    private final Instant availableAt;

    public OutboxEvent(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            int schemaVersion,
            Map<String, Object> safePayload,
            Instant createdAt,
            Instant availableAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.aggregateType = requireToken(aggregateType, "aggregateType", MAX_AGGREGATE_TYPE_LENGTH);
        this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId");
        this.eventType = requireToken(eventType, "eventType", MAX_EVENT_TYPE_LENGTH);
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be >= 1");
        }
        this.schemaVersion = schemaVersion;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.availableAt = Objects.requireNonNull(availableAt, "availableAt");
        if (availableAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("availableAt cannot precede createdAt");
        }
        Map<String, Object> payload =
                Map.copyOf(Objects.requireNonNull(safePayload, "safePayload"));
        assertPayloadSafe(payload);
        this.safePayload = payload;
    }

    public static OutboxEvent create(
            String aggregateType,
            UUID aggregateId,
            String eventType,
            int schemaVersion,
            Map<String, Object> safePayload,
            Instant createdAt,
            Instant availableAt) {
        return new OutboxEvent(
                UuidV7.newId(),
                aggregateType,
                aggregateId,
                eventType,
                schemaVersion,
                safePayload,
                createdAt,
                availableAt);
    }

    public UUID id() {
        return id;
    }

    public String aggregateType() {
        return aggregateType;
    }

    public UUID aggregateId() {
        return aggregateId;
    }

    public String eventType() {
        return eventType;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public Map<String, Object> safePayload() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(safePayload));
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant availableAt() {
        return availableAt;
    }

    /** Aggregate identity as {@code type:id}. */
    public String aggregate() {
        return aggregateType + ":" + aggregateId;
    }

    public static void assertPayloadSafe(Map<String, Object> payload) {
        Objects.requireNonNull(payload, "payload");
        int size = estimateUtf8Size(payload);
        if (size > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException(
                    "outbox payload exceeds max size of " + MAX_PAYLOAD_BYTES + " bytes");
        }
        scanProhibitedFields(payload, "");
    }

    static void scanProhibitedFields(Object node, String path) {
        if (node == null) {
            return;
        }
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                String normalized = key.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
                if (PROHIBITED_PAYLOAD_FIELDS.contains(normalized)
                        || PROHIBITED_PAYLOAD_FIELDS.contains(key.toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException(
                            "outbox payload contains prohibited field: " + path + key);
                }
                scanProhibitedFields(entry.getValue(), path + key + ".");
            }
            return;
        }
        if (node instanceof Iterable<?> iterable) {
            int i = 0;
            for (Object item : iterable) {
                scanProhibitedFields(item, path + "[" + i + "].");
                i++;
            }
        }
    }

    static int estimateUtf8Size(Map<String, Object> payload) {
        // Conservative JSON-like size estimate without pulling a full serializer dependency cycle.
        return roughJson(payload).getBytes(StandardCharsets.UTF_8).length;
    }

    private static String roughJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String s) {
            return "\"" + s.replace("\"", "\\\"") + "\"";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        if (value instanceof Map<?, ?> map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(roughJson(String.valueOf(e.getKey())));
                sb.append(':');
                sb.append(roughJson(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (value instanceof Iterable<?> iterable) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object item : iterable) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(roughJson(item));
            }
            return sb.append(']').toString();
        }
        return roughJson(String.valueOf(value));
    }

    private static String requireToken(String value, String name, int maxLen) {
        Objects.requireNonNull(value, name);
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLen) {
            throw new IllegalArgumentException(name + " must contain 1.." + maxLen + " characters");
        }
        return trimmed;
    }
}
