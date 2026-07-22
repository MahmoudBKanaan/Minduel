package com.minduel.audit.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxEventEntityMappingTest {
    @Test
    void mapsEveryOutboxColumnExplicitly() throws Exception {
        assertThat(OutboxEventEntity.class).hasAnnotation(Entity.class);
        Table table = OutboxEventEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("outbox_event");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("aggregateType", "aggregate_type"),
                        Map.entry("aggregateId", "aggregate_id"),
                        Map.entry("eventType", "event_type"),
                        Map.entry("payloadJson", "payload_json"),
                        Map.entry("createdAt", "created_at"),
                        Map.entry("availableAt", "available_at"),
                        Map.entry("publishedAt", "published_at"),
                        Map.entry("attempts", "attempts"),
                        Map.entry("lastErrorCode", "last_error_code"))
                .entrySet()) {
            Field field = OutboxEventEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void copiesPayloadDefensivelyAndIsNotAnApiContract() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("battleId", "b1");
        Instant created = Instant.parse("2026-07-18T12:00:00Z");
        OutboxEventEntity entity = new OutboxEventEntity(
                UUID.randomUUID(),
                "battle",
                UUID.randomUUID(),
                "battle.result.ready",
                payload,
                created,
                created,
                null,
                0,
                null);
        payload.put("email", "x@example.com");
        assertThat(entity.getPayloadJson()).containsEntry("battleId", "b1").doesNotContainKey("email");
        assertThatThrownBy(() -> new OutboxEventEntity(
                        UUID.randomUUID(),
                        "battle",
                        UUID.randomUUID(),
                        "battle.result.ready",
                        Map.of(),
                        created,
                        created.minusSeconds(1),
                        null,
                        0,
                        null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("availableAt");
        assertThat(OutboxEventEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
