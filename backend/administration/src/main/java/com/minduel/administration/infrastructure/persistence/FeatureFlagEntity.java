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

/** Internal environment-scoped feature flag; never return this entity from an API. */
@Entity
@Table(name = "feature_flag", schema = "minduel")
public class FeatureFlagEntity {
    private static final Set<String> ENVIRONMENTS =
            Set.of("LOCAL", "ACADEMIC", "STAGING", "PRODUCTION");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "key", nullable = false, updatable = false, length = 100)
    private String key;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "value_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> valueJson;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "environment", nullable = false, updatable = false, length = 20)
    private String environment;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FeatureFlagEntity() {}

    public FeatureFlagEntity(
            UUID id,
            String key,
            Map<String, Object> valueJson,
            long version,
            String environment,
            boolean enabled,
            UUID updatedBy,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.key = Objects.requireNonNull(key, "key");
        this.valueJson = Map.copyOf(Objects.requireNonNull(valueJson, "valueJson"));
        this.version = version;
        this.environment = Objects.requireNonNull(environment, "environment");
        this.enabled = enabled;
        this.updatedBy = Objects.requireNonNull(updatedBy, "updatedBy");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        if (key.isBlank() || key.length() > 100) {
            throw new IllegalArgumentException("key must contain 1..100 characters");
        }
        if (!ENVIRONMENTS.contains(environment)) {
            throw new IllegalArgumentException("unsupported environment");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getKey() {
        return key;
    }

    public Map<String, Object> getValueJson() {
        return new LinkedHashMap<>(valueJson);
    }

    public long getVersion() {
        return version;
    }

    public String getEnvironment() {
        return environment;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
