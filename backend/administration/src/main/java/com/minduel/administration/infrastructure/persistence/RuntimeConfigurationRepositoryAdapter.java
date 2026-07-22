package com.minduel.administration.infrastructure.persistence;

import com.minduel.administration.domain.RuntimeConfiguration;
import com.minduel.administration.domain.RuntimeConfigurationRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RuntimeConfigurationRepositoryAdapter implements RuntimeConfigurationRepository {
    private final SpringDataRuntimeConfigurationRepository configurations;

    RuntimeConfigurationRepositoryAdapter(SpringDataRuntimeConfigurationRepository configurations) {
        this.configurations = configurations;
    }

    @Override
    @Transactional
    public RuntimeConfiguration create(RuntimeConfiguration configuration) {
        return toDomain(configurations.saveAndFlush(new RuntimeConfigurationEntity(
                configuration.id(),
                configuration.key(),
                configuration.valueJson(),
                configuration.schemaVersion(),
                configuration.version(),
                configuration.environment(),
                configuration.updatedBy(),
                configuration.updatedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RuntimeConfiguration> findById(UUID id) {
        return configurations.findById(id).map(RuntimeConfigurationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RuntimeConfiguration> findByKeyAndEnvironment(String key, String environment) {
        return configurations
                .findByKeyAndEnvironment(key, environment)
                .map(RuntimeConfigurationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RuntimeConfiguration> findByEnvironment(String environment) {
        return configurations.findByEnvironmentOrderByKeyAsc(environment).stream()
                .map(RuntimeConfigurationRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean update(
            UUID id,
            long expectedVersion,
            Map<String, Object> valueJson,
            int schemaVersion,
            UUID updatedBy) {
        if (schemaVersion < 1 || valueJson == null) {
            return false;
        }
        Object type = valueJson.get("type");
        if (!(type instanceof String typeName)
                || typeName.isBlank()
                || typeName.length() > 80
                || !valueJson.containsKey("value")) {
            return false;
        }
        return configurations.updateIfCurrent(
                        id, expectedVersion, toJson(valueJson), schemaVersion, updatedBy)
                == 1;
    }

    private static RuntimeConfiguration toDomain(RuntimeConfigurationEntity entity) {
        return new RuntimeConfiguration(
                entity.getId(),
                entity.getKey(),
                entity.getValueJson(),
                entity.getSchemaVersion(),
                entity.getVersion(),
                entity.getEnvironment(),
                entity.getUpdatedBy(),
                entity.getUpdatedAt());
    }

    private static String toJson(Map<String, Object> valueJson) {
        String type = String.valueOf(valueJson.get("type"));
        Object value = valueJson.get("value");
        return "{\"type\":" + quote(type) + ",\"value\":" + literal(value) + "}";
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String literal(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        return quote(String.valueOf(value));
    }
}

