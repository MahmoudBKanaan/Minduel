package com.minduel.audit.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditEventEntityMappingTest {
    @Test
    void mapsEveryAuditEventColumnExplicitlyWithCompositeIdentity() throws Exception {
        assertThat(AuditEventEntity.class).hasAnnotation(Entity.class);
        assertThat(AuditEventEntity.class.getAnnotation(IdClass.class).value())
                .isEqualTo(AuditEventEntity.AuditEventId.class);
        Table table = AuditEventEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("audit_event");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("actorType", "actor_type"),
                        Map.entry("actorId", "actor_id"),
                        Map.entry("action", "action"),
                        Map.entry("objectType", "object_type"),
                        Map.entry("objectId", "object_id"),
                        Map.entry("purpose", "purpose"),
                        Map.entry("outcome", "outcome"),
                        Map.entry("correlationId", "correlation_id"),
                        Map.entry("metadata", "metadata"),
                        Map.entry("occurredAt", "occurred_at"))
                .entrySet()) {
            Field field = AuditEventEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void copiesMetadataDefensivelyAndIsNotAnApiContract() {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("ipHash", "x");
        Instant occurred = Instant.parse("2026-07-18T12:00:00Z");
        AuditEventEntity entity = new AuditEventEntity(
                UUID.randomUUID(),
                "SYSTEM",
                null,
                "privacy.request.created",
                "privacy_request",
                UUID.randomUUID(),
                "accountability",
                "SUCCESS",
                UUID.randomUUID(),
                metadata,
                occurred);
        metadata.put("mutated", true);
        assertThat(entity.getMetadata()).containsEntry("ipHash", "x").doesNotContainKey("mutated");
        assertThatThrownBy(() -> new AuditEventEntity(
                        UUID.randomUUID(),
                        "UNKNOWN",
                        null,
                        "x",
                        "y",
                        null,
                        "z",
                        "SUCCESS",
                        UUID.randomUUID(),
                        Map.of(),
                        occurred))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(AuditEventEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
