package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationPreferenceEntityMappingTest {
    @Test
    void mapsEveryPreferenceColumnExplicitly() throws Exception {
        assertThat(NotificationPreferenceEntity.class).hasAnnotation(Entity.class);
        Table table = NotificationPreferenceEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("notification_preference");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "accountId", "account_id",
                        "matchEnabled", "match_enabled",
                        "securityEnabled", "security_enabled",
                        "moderationEnabled", "moderation_enabled",
                        "operationsEnabled", "operations_enabled",
                        "marketingEnabled", "marketing_enabled",
                        "version", "version",
                        "updatedAt", "updated_at")
                .entrySet()) {
            Field field = NotificationPreferenceEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
        assertThat(NotificationPreferenceEntity.class
                        .getDeclaredField("version")
                        .getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void rejectsDisabledSecurityAndIsNotAnApiContract() {
        Instant updatedAt = Instant.parse("2026-07-18T12:00:00Z");
        NotificationPreferenceEntity entity =
                new NotificationPreferenceEntity(UUID.randomUUID(), true, true, true, true, false, 0, updatedAt);
        assertThat(entity.isSecurityEnabled()).isTrue();
        assertThat(entity.isMarketingEnabled()).isFalse();
        assertThatThrownBy(() -> new NotificationPreferenceEntity(
                        UUID.randomUUID(), true, false, true, true, false, 0, updatedAt))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("security");
        assertThat(NotificationPreferenceEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
