package com.minduel.administration.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Environment-scoped runtime configuration with a typed JSON value envelope. */
public record RuntimeConfiguration(
        UUID id,
        String key,
        Map<String, Object> valueJson,
        int schemaVersion,
        long version,
        String environment,
        UUID updatedBy,
        Instant updatedAt) {
    private static final Set<String> ENVIRONMENTS =
            Set.of("LOCAL", "ACADEMIC", "STAGING", "PRODUCTION");

    public RuntimeConfiguration {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(environment, "environment");
        Objects.requireNonNull(updatedBy, "updatedBy");
        Objects.requireNonNull(updatedAt, "updatedAt");
        valueJson = Map.copyOf(Objects.requireNonNull(valueJson, "valueJson"));
        if (key.isBlank() || key.length() > 100) {
            throw new IllegalArgumentException("key must contain 1..100 characters");
        }
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be at least 1");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
        if (!ENVIRONMENTS.contains(environment)) {
            throw new IllegalArgumentException("unsupported environment");
        }
        Object type = valueJson.get("type");
        if (!(type instanceof String typeName)
                || typeName.isBlank()
                || typeName.length() > 80
                || !valueJson.containsKey("value")) {
            throw new IllegalArgumentException(
                    "valueJson must be a typed envelope with string type and value");
        }
    }

    @Override
    public Map<String, Object> valueJson() {
        return new LinkedHashMap<>(valueJson);
    }
}
