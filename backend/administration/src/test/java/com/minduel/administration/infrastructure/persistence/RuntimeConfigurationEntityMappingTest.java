package com.minduel.administration.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RuntimeConfigurationEntityMappingTest {
    @Test
    void mapsEveryRuntimeConfigurationColumnExplicitly() throws Exception {
        assertThat(RuntimeConfigurationEntity.class).hasAnnotation(Entity.class);
        Table table = RuntimeConfigurationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("runtime_configuration");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "key", "key",
                        "valueJson", "value_json",
                        "schemaVersion", "schema_version",
                        "version", "version",
                        "environment", "environment",
                        "updatedBy", "updated_by",
                        "updatedAt", "updated_at")
                .entrySet()) {
            Field field = RuntimeConfigurationEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
        assertThat(RuntimeConfigurationEntity.class
                        .getDeclaredField("version")
                        .getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void enforcesTypedEnvelopeAndIsNotAnApiContract() {
        Map<String, Object> value = new HashMap<>();
        value.put("type", "integer");
        value.put("value", 42);
        Instant updatedAt = Instant.parse("2026-07-18T12:00:00Z");
        RuntimeConfigurationEntity entity = new RuntimeConfigurationEntity(
                UUID.randomUUID(),
                "matchmaking.max_wait_seconds",
                value,
                1,
                0,
                "PRODUCTION",
                UUID.randomUUID(),
                updatedAt);
        value.put("mutated", true);
        assertThat(entity.getValueJson())
                .containsEntry("type", "integer")
                .containsEntry("value", 42)
                .doesNotContainKey("mutated");
        assertThat(entity.getSchemaVersion()).isEqualTo(1);
        assertThatThrownBy(() -> new RuntimeConfigurationEntity(
                        UUID.randomUUID(),
                        "matchmaking.max_wait_seconds",
                        Map.of("value", 1),
                        1,
                        0,
                        "PRODUCTION",
                        UUID.randomUUID(),
                        updatedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("typed envelope");
        assertThatThrownBy(() -> new RuntimeConfigurationEntity(
                        UUID.randomUUID(),
                        "matchmaking.max_wait_seconds",
                        Map.of("type", "integer", "value", 1),
                        0,
                        0,
                        "PRODUCTION",
                        UUID.randomUUID(),
                        updatedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("schemaVersion");
        assertThat(RuntimeConfigurationEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
