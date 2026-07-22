package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PrivacyRequestEntityMappingTest {
    @Test
    void mapsEveryPrivacyRequestColumnExplicitly() throws Exception {
        assertThat(PrivacyRequestEntity.class).hasAnnotation(Entity.class);
        Table table = PrivacyRequestEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("privacy_request");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("accountId", "account_id"),
                        Map.entry("type", "type"),
                        Map.entry("status", "status"),
                        Map.entry("requestedAt", "requested_at"),
                        Map.entry("dueAt", "due_at"),
                        Map.entry("completedAt", "completed_at"),
                        Map.entry("exportObjectKey", "export_object_key"),
                        Map.entry("expiresAt", "expires_at"),
                        Map.entry("retainedScope", "retained_scope"),
                        Map.entry("version", "version"))
                .entrySet()) {
            Field field = PrivacyRequestEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
        assertThat(PrivacyRequestEntity.class.getDeclaredField("version").getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void copiesRetainedScopeAndIsNotAnApiContract() {
        Instant requested = Instant.parse("2026-07-18T12:00:00Z");
        List<String> scope = new java.util.ArrayList<>(List.of("legal_hold"));
        PrivacyRequestEntity entity = new PrivacyRequestEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "DELETION",
                "REQUESTED",
                requested,
                requested.plusSeconds(86400),
                null,
                null,
                null,
                scope,
                0);
        scope.add("mutated");
        assertThat(entity.getRetainedScope()).containsExactly("legal_hold");
        assertThatThrownBy(() -> new PrivacyRequestEntity(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "UNKNOWN",
                        "REQUESTED",
                        requested,
                        requested.plusSeconds(1),
                        null,
                        null,
                        null,
                        List.of(),
                        0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(PrivacyRequestEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
