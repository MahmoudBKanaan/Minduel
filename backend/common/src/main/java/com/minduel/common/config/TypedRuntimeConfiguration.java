package com.minduel.common.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.common.json.StrictObjectMapperConfig;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads typed runtime configuration documents by key and version, validating each document against
 * a registered JSON-schema-like contract (required fields, types, minimum version).
 *
 * <p>Unknown keys, wrong JSON types and stale versions fail closed unless a safe default is
 * registered for that key.
 */
public final class TypedRuntimeConfiguration {
    private final ObjectMapper mapper;
    private final Map<String, SchemaRegistration<?>> schemas = new ConcurrentHashMap<>();
    private final Map<ConfigCoordinate, JsonNode> documents = new ConcurrentHashMap<>();

    public TypedRuntimeConfiguration() {
        this(StrictObjectMapperConfig.commandObjectMapper());
    }

    public TypedRuntimeConfiguration(ObjectMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    public <T> void registerSchema(String key, int minimumVersion, Class<T> type, JsonNode schema) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(schema, "schema");
        if (key.isBlank() || key.length() > 128) {
            throw new IllegalArgumentException("key must be 1..128 characters");
        }
        if (minimumVersion < 1) {
            throw new IllegalArgumentException("minimumVersion must be >= 1");
        }
        schemas.put(key, new SchemaRegistration<>(key, minimumVersion, type, schema.deepCopy(), null));
    }

    public <T> void registerSchemaWithDefault(
            String key, int minimumVersion, Class<T> type, JsonNode schema, T safeDefault) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(schema, "schema");
        Objects.requireNonNull(safeDefault, "safeDefault");
        if (minimumVersion < 1) {
            throw new IllegalArgumentException("minimumVersion must be >= 1");
        }
        schemas.put(key, new SchemaRegistration<>(key, minimumVersion, type, schema.deepCopy(), safeDefault));
    }

    /** Stores a raw JSON document for {@code key} at {@code version} after schema validation. */
    public void putDocument(String key, int version, String json) {
        SchemaRegistration<?> registration = requireSchema(key);
        if (version < registration.minimumVersion()) {
            throw new ConfigurationException(
                    ConfigurationError.STALE_VERSION,
                    "version " + version + " is stale; minimum is " + registration.minimumVersion());
        }
        final JsonNode node;
        try {
            node = mapper.readTree(json);
        } catch (Exception ex) {
            throw new ConfigurationException(ConfigurationError.INVALID_JSON, "document is not valid JSON", ex);
        }
        validateAgainstSchema(node, registration.schema());
        documents.put(new ConfigCoordinate(key, version), node);
    }

    /**
     * Loads and binds the configuration document for {@code key} at {@code version}.
     *
     * @throws ConfigurationException for unknown key, wrong type binding, stale version, or missing
     *     document without a safe default
     */
    public <T> T get(String key, int version, Class<T> type) {
        SchemaRegistration<?> registration = schemas.get(key);
        if (registration == null) {
            throw new ConfigurationException(ConfigurationError.UNKNOWN_KEY, "unknown configuration key: " + key);
        }
        if (!registration.type().equals(type)) {
            throw new ConfigurationException(
                    ConfigurationError.WRONG_TYPE,
                    "registered type is " + registration.type().getName() + " not " + type.getName());
        }
        if (version < registration.minimumVersion()) {
            return defaultOrThrow(
                    registration,
                    ConfigurationError.STALE_VERSION,
                    "version " + version + " is stale; minimum is " + registration.minimumVersion());
        }
        JsonNode node = documents.get(new ConfigCoordinate(key, version));
        if (node == null) {
            return defaultOrThrow(
                    registration, ConfigurationError.MISSING_DOCUMENT, "no document for " + key + "@" + version);
        }
        try {
            validateAgainstSchema(node, registration.schema());
            return mapper.treeToValue(node, type);
        } catch (ConfigurationException ex) {
            throw ex;
        } catch (Exception ex) {
            return defaultOrThrow(
                    registration,
                    ConfigurationError.WRONG_TYPE,
                    "failed to bind document to " + type.getName() + ": " + ex.getMessage());
        }
    }

    public Optional<Integer> minimumVersion(String key) {
        SchemaRegistration<?> registration = schemas.get(key);
        return registration == null ? Optional.empty() : Optional.of(registration.minimumVersion());
    }

    public Map<String, Integer> registeredMinimumVersions() {
        Map<String, Integer> copy = new LinkedHashMap<>();
        schemas.forEach((k, v) -> copy.put(k, v.minimumVersion()));
        return Collections.unmodifiableMap(copy);
    }

    @SuppressWarnings("unchecked")
    private <T> T defaultOrThrow(SchemaRegistration<?> registration, ConfigurationError error, String message) {
        if (registration.safeDefault() != null) {
            return (T) registration.safeDefault();
        }
        throw new ConfigurationException(error, message);
    }

    private SchemaRegistration<?> requireSchema(String key) {
        SchemaRegistration<?> registration = schemas.get(key);
        if (registration == null) {
            throw new ConfigurationException(ConfigurationError.UNKNOWN_KEY, "unknown configuration key: " + key);
        }
        return registration;
    }

    /**
     * Minimal JSON Schema subset: {@code type}, {@code required}, {@code properties} with per-field
     * {@code type}, and optional {@code enum}.
     */
    static void validateAgainstSchema(JsonNode document, JsonNode schema) {
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(schema, "schema");
        String expectedType = textOr(schema.get("type"), "object");
        assertJsonType(document, expectedType, "$");

        if (document.isObject()
                && schema.has("required")
                && schema.get("required").isArray()) {
            for (JsonNode required : schema.get("required")) {
                String field = required.asText();
                if (!document.has(field) || document.get(field).isNull()) {
                    throw new ConfigurationException(
                            ConfigurationError.SCHEMA_VIOLATION, "missing required field: " + field);
                }
            }
        }

        if (document.isObject()
                && schema.has("properties")
                && schema.get("properties").isObject()) {
            JsonNode properties = schema.get("properties");
            var fields = document.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                JsonNode propertySchema = properties.get(entry.getKey());
                if (propertySchema == null) {
                    // Unknown properties are rejected for operational config (strict).
                    throw new ConfigurationException(
                            ConfigurationError.SCHEMA_VIOLATION, "unknown property: " + entry.getKey());
                }
                if (propertySchema.has("type")) {
                    assertJsonType(entry.getValue(), propertySchema.get("type").asText(), entry.getKey());
                }
                if (propertySchema.has("enum") && propertySchema.get("enum").isArray()) {
                    boolean match = false;
                    for (JsonNode option : propertySchema.get("enum")) {
                        if (option.equals(entry.getValue())) {
                            match = true;
                            break;
                        }
                    }
                    if (!match) {
                        throw new ConfigurationException(
                                ConfigurationError.SCHEMA_VIOLATION,
                                "value not in enum for property: " + entry.getKey());
                    }
                }
            }
        }
    }

    private static void assertJsonType(JsonNode node, String type, String path) {
        boolean ok =
                switch (type) {
                    case "object" -> node.isObject();
                    case "array" -> node.isArray();
                    case "string" -> node.isTextual();
                    case "integer" -> node.isIntegralNumber();
                    case "number" -> node.isNumber();
                    case "boolean" -> node.isBoolean();
                    case "null" -> node.isNull();
                    default ->
                        throw new ConfigurationException(
                                ConfigurationError.SCHEMA_VIOLATION, "unsupported schema type: " + type);
                };
        if (!ok) {
            throw new ConfigurationException(ConfigurationError.WRONG_TYPE, "expected " + type + " at " + path);
        }
    }

    private static String textOr(JsonNode node, String defaultValue) {
        return node == null || node.isNull() ? defaultValue : node.asText();
    }

    public enum ConfigurationError {
        UNKNOWN_KEY,
        WRONG_TYPE,
        STALE_VERSION,
        MISSING_DOCUMENT,
        INVALID_JSON,
        SCHEMA_VIOLATION
    }

    public static final class ConfigurationException extends RuntimeException {
        private final ConfigurationError error;

        public ConfigurationException(ConfigurationError error, String message) {
            super(message);
            this.error = Objects.requireNonNull(error, "error");
        }

        public ConfigurationException(ConfigurationError error, String message, Throwable cause) {
            super(message, cause);
            this.error = Objects.requireNonNull(error, "error");
        }

        public ConfigurationError error() {
            return error;
        }
    }

    private record ConfigCoordinate(String key, int version) {}

    private record SchemaRegistration<T>(
            String key, int minimumVersion, Class<T> type, JsonNode schema, T safeDefault) {}
}
