package com.minduel.matchmaking.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.json.StrictObjectMapperConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Registers and seeds {@link QueueRateLimitConfiguration} in {@link TypedRuntimeConfiguration}
 * (KB §16.2). Provides JSON schema, safe defaults, and administration-compatible typed envelopes.
 */
public final class QueueRateLimitConfigurationSupport {
    private QueueRateLimitConfigurationSupport() {}

    /** JSON Schema subset understood by {@link TypedRuntimeConfiguration}. */
    public static JsonNode schema(ObjectMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        ObjectNode root = mapper.createObjectNode();
        root.put("type", "object");
        root.putArray("required").add("queueJoin").add("queueCancel").add("matchDeclineOrTimeout");
        ObjectNode properties = root.putObject("properties");
        properties.set("queueJoin", actionLimitSchema(mapper));
        properties.set("queueCancel", actionLimitSchema(mapper));
        properties.set("matchDeclineOrTimeout", actionLimitSchema(mapper));
        return root;
    }

    private static ObjectNode actionLimitSchema(ObjectMapper mapper) {
        ObjectNode node = mapper.createObjectNode();
        node.put("type", "object");
        // Nested required/properties are validated shallowly by TypedRuntimeConfiguration for
        // top-level fields; action limits are still bound and validated by the record constructor.
        ObjectNode properties = node.putObject("properties");
        properties.putObject("maxActions").put("type", "integer");
        properties.putObject("windowSeconds").put("type", "integer");
        return node;
    }

    /**
     * Registers schema with safe initial defaults and stores the versioned initial document when
     * absent.
     */
    public static void register(TypedRuntimeConfiguration runtime) {
        register(runtime, StrictObjectMapperConfig.commandObjectMapper());
    }

    public static void register(TypedRuntimeConfiguration runtime, ObjectMapper mapper) {
        Objects.requireNonNull(runtime, "runtime");
        Objects.requireNonNull(mapper, "mapper");
        QueueRateLimitConfiguration defaults = QueueRateLimitConfiguration.initialDefaults();
        runtime.registerSchemaWithDefault(
                QueueRateLimitConfiguration.CONFIG_KEY,
                QueueRateLimitConfiguration.SCHEMA_VERSION,
                QueueRateLimitConfiguration.class,
                schema(mapper),
                defaults);
        try {
            String json = mapper.writeValueAsString(defaults);
            runtime.putDocument(
                    QueueRateLimitConfiguration.CONFIG_KEY,
                    QueueRateLimitConfiguration.SCHEMA_VERSION,
                    json);
        } catch (Exception ex) {
            throw new IllegalStateException("failed to seed queue rate limit configuration", ex);
        }
    }

    /** Loads the active typed configuration (falls back to registered safe defaults). */
    public static QueueRateLimitConfiguration load(TypedRuntimeConfiguration runtime) {
        Objects.requireNonNull(runtime, "runtime");
        return runtime.get(
                QueueRateLimitConfiguration.CONFIG_KEY,
                QueueRateLimitConfiguration.SCHEMA_VERSION,
                QueueRateLimitConfiguration.class);
    }

    /**
     * Administration {@code RuntimeConfiguration}-compatible typed envelope: {@code type} +
     * {@code value}.
     */
    public static Map<String, Object> toRuntimeEnvelope(QueueRateLimitConfiguration config) {
        Objects.requireNonNull(config, "config");
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("queueJoin", actionMap(config.queueJoin()));
        value.put("queueCancel", actionMap(config.queueCancel()));
        value.put("matchDeclineOrTimeout", actionMap(config.matchDeclineOrTimeout()));

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", QueueRateLimitConfiguration.TYPE_NAME);
        envelope.put("value", value);
        envelope.put("schemaVersion", QueueRateLimitConfiguration.SCHEMA_VERSION);
        return Map.copyOf(envelope);
    }

    @SuppressWarnings("unchecked")
    public static QueueRateLimitConfiguration fromRuntimeEnvelope(Map<String, Object> envelope) {
        Objects.requireNonNull(envelope, "envelope");
        Object type = envelope.get("type");
        if (!(type instanceof String typeName)
                || !QueueRateLimitConfiguration.TYPE_NAME.equals(typeName)) {
            throw new IllegalArgumentException("envelope type must be " + QueueRateLimitConfiguration.TYPE_NAME);
        }
        Object rawValue = envelope.get("value");
        if (!(rawValue instanceof Map<?, ?> valueMap)) {
            throw new IllegalArgumentException("envelope value must be an object");
        }
        return new QueueRateLimitConfiguration(
                readAction((Map<String, Object>) valueMap.get("queueJoin")),
                readAction((Map<String, Object>) valueMap.get("queueCancel")),
                readAction((Map<String, Object>) valueMap.get("matchDeclineOrTimeout")));
    }

    private static Map<String, Object> actionMap(QueueRateLimitConfiguration.ActionLimit limit) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("maxActions", limit.maxActions());
        map.put("windowSeconds", limit.windowSeconds());
        return map;
    }

    private static QueueRateLimitConfiguration.ActionLimit readAction(Map<String, Object> map) {
        if (map == null) {
            throw new IllegalArgumentException("action limit object required");
        }
        return new QueueRateLimitConfiguration.ActionLimit(
                toInt(map.get("maxActions"), "maxActions"),
                toLong(map.get("windowSeconds"), "windowSeconds"));
    }

    private static int toInt(Object value, String name) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        throw new IllegalArgumentException(name + " must be an integer");
    }

    private static long toLong(Object value, String name) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        throw new IllegalArgumentException(name + " must be an integer");
    }
}
