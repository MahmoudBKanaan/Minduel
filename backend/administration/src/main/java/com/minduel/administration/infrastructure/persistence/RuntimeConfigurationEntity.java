package com.minduel.administration.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Internal environment-scoped runtime configuration with typed JSON envelope; never return this
 * entity from an API.
 */
@Entity
@Table(name = "runtime_configuration", schema = "minduel")
public class RuntimeConfigurationEntity implements Persistable<UUID> {
    private static final Set<String> ENVIRONMENTS = Set.of("LOCAL", "ACADEMIC", "STAGING", "PRODUCTION");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "key", nullable = false, updatable = false, length = 100)
    private String key;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "value_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> valueJson;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "environment", nullable = false, updatable = false, length = 20)
    private String environment;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RuntimeConfigurationEntity() {}

    public RuntimeConfigurationEntity(
            UUID id,
            String key,
            Map<String, Object> valueJson,
            int schemaVersion,
            long version,
            String environment,
            UUID updatedBy,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.key = Objects.requireNonNull(key, "key");
        this.valueJson = Map.copyOf(Objects.requireNonNull(valueJson, "valueJson"));
        this.schemaVersion = schemaVersion;
        this.version = version;
        this.environment = Objects.requireNonNull(environment, "environment");
        this.updatedBy = Objects.requireNonNull(updatedBy, "updatedBy");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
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
        Object type = this.valueJson.get("type");
        if (!(type instanceof String typeName)
                || typeName.isBlank()
                || typeName.length() > 80
                || !this.valueJson.containsKey("value")) {
            throw new IllegalArgumentException("valueJson must be a typed envelope with string type and value");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return true;
    }

    public String getKey() {
        return key;
    }

    public Map<String, Object> getValueJson() {
        return new LinkedHashMap<>(valueJson);
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public long getVersion() {
        return version;
    }

    public String getEnvironment() {
        return environment;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
