package com.minduel.analytics.infrastructure.persistence;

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

class AnalyticsEventEntityMappingTest {
    @Test
    void mapsEveryAnalyticsEventColumnExplicitly() throws Exception {
        assertThat(AnalyticsEventEntity.class).hasAnnotation(Entity.class);
        Table table = AnalyticsEventEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("analytics_event");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "accountPseudonym", "account_pseudonym",
                        "eventName", "event_name",
                        "schemaVersion", "schema_version",
                        "payloadJson", "payload_json",
                        "consentClass", "consent_class",
                        "occurredAt", "occurred_at")
                .entrySet()) {
            Field field = AnalyticsEventEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void rejectsProhibitedPayloadKeysAndIsNotAnApiContract() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("screen", "home");
        Instant occurred = Instant.parse("2026-07-18T12:00:00Z");
        AnalyticsEventEntity entity = new AnalyticsEventEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "screen.viewed",
                1,
                payload,
                "OPTIONAL",
                occurred);
        payload.put("answer", "yes");
        assertThat(entity.getPayloadJson()).containsEntry("screen", "home").doesNotContainKey("answer");
        assertThatThrownBy(() -> new AnalyticsEventEntity(
                        UUID.randomUUID(),
                        null,
                        "assessment.completed",
                        1,
                        Map.of("answers", Map.of("q1", true)),
                        "ESSENTIAL",
                        occurred))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("vectors, answers or report notes");
        assertThatThrownBy(() -> new AnalyticsEventEntity(
                        UUID.randomUUID(),
                        null,
                        "match.found",
                        1,
                        Map.of("vector", new float[] {0.1f}),
                        "ESSENTIAL",
                        occurred))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(AnalyticsEventEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
