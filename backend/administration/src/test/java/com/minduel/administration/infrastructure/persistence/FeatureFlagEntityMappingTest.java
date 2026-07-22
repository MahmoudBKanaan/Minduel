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

class FeatureFlagEntityMappingTest {
    @Test
    void mapsEveryFeatureFlagColumnExplicitly() throws Exception {
        assertThat(FeatureFlagEntity.class).hasAnnotation(Entity.class);
        Table table = FeatureFlagEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("feature_flag");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "key", "key",
                        "valueJson", "value_json",
                        "version", "version",
                        "environment", "environment",
                        "enabled", "enabled",
                        "updatedBy", "updated_by",
                        "updatedAt", "updated_at")
                .entrySet()) {
            Field field = FeatureFlagEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
        assertThat(FeatureFlagEntity.class.getDeclaredField("version").getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void copiesValueJsonDefensivelyAndIsNotAnApiContract() {
        Map<String, Object> value = new HashMap<>();
        value.put("rollout", 10);
        Instant updatedAt = Instant.parse("2026-07-18T12:00:00Z");
        FeatureFlagEntity entity = new FeatureFlagEntity(
                UUID.randomUUID(),
                "matchmaking.beta",
                value,
                0,
                "STAGING",
                true,
                UUID.randomUUID(),
                updatedAt);
        value.put("secret", "x");
        assertThat(entity.getValueJson()).containsEntry("rollout", 10).doesNotContainKey("secret");
        assertThatThrownBy(() -> new FeatureFlagEntity(
                        UUID.randomUUID(),
                        "matchmaking.beta",
                        Map.of(),
                        0,
                        "UNKNOWN",
                        false,
                        UUID.randomUUID(),
                        updatedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("environment");
        assertThat(FeatureFlagEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
