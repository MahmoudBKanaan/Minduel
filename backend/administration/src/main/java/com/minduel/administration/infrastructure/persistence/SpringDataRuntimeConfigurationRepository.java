package com.minduel.administration.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use RuntimeConfigurationRepository. */
interface SpringDataRuntimeConfigurationRepository extends Repository<RuntimeConfigurationEntity, UUID> {
    RuntimeConfigurationEntity saveAndFlush(RuntimeConfigurationEntity configuration);

    Optional<RuntimeConfigurationEntity> findById(UUID id);

    Optional<RuntimeConfigurationEntity> findByKeyAndEnvironment(String key, String environment);

    List<RuntimeConfigurationEntity> findByEnvironmentOrderByKeyAsc(String environment);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.runtime_configuration
               SET value_json = CAST(:valueJson AS jsonb),
                   schema_version = :schemaVersion,
                   updated_by = :updatedBy,
                   version = version + 1
             WHERE id = :id
               AND version = :expectedVersion
               AND :schemaVersion >= 1
               AND jsonb_typeof(CAST(:valueJson AS jsonb)) = 'object'
               AND jsonb_exists(CAST(:valueJson AS jsonb), 'type')
               AND jsonb_typeof(CAST(:valueJson AS jsonb) -> 'type') = 'string'
               AND length(btrim(CAST(:valueJson AS jsonb) ->> 'type')) BETWEEN 1 AND 80
               AND jsonb_exists(CAST(:valueJson AS jsonb), 'value')
            """, nativeQuery = true)
    int updateIfCurrent(
            @Param("id") UUID id,
            @Param("expectedVersion") long expectedVersion,
            @Param("valueJson") String valueJson,
            @Param("schemaVersion") int schemaVersion,
            @Param("updatedBy") UUID updatedBy);
}
