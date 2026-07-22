package com.minduel.administration.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface RuntimeConfigurationRepository {
    RuntimeConfiguration create(RuntimeConfiguration configuration);

    Optional<RuntimeConfiguration> findById(UUID id);

    Optional<RuntimeConfiguration> findByKeyAndEnvironment(String key, String environment);

    List<RuntimeConfiguration> findByEnvironment(String environment);

    /**
     * Conditionally updates value, schema version and actor when the stored version matches. Returns
     * true only when one row was updated (optimistic single-writer semantics).
     */
    boolean update(
            UUID id,
            long expectedVersion,
            Map<String, Object> valueJson,
            int schemaVersion,
            UUID updatedBy);
}
