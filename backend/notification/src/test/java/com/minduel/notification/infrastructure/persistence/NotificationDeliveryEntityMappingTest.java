package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationDeliveryEntityMappingTest {
    @Test
    void mapsEveryDeliveryColumnExplicitly() throws Exception {
        assertThat(NotificationDeliveryEntity.class).hasAnnotation(Entity.class);
        Table table = NotificationDeliveryEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("notification_delivery");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("accountId", "account_id"),
                        Map.entry("eventId", "event_id"),
                        Map.entry("templateKey", "template_key"),
                        Map.entry("language", "language"),
                        Map.entry("status", "status"),
                        Map.entry("providerMessageId", "provider_message_id"),
                        Map.entry("attempts", "attempts"),
                        Map.entry("createdAt", "created_at"),
                        Map.entry("deliveredAt", "delivered_at"))
                .entrySet()) {
            Field field = NotificationDeliveryEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void enforcesDeliveryInvariantsAndIsNotAnApiContract() {
        Instant created = Instant.parse("2026-07-18T12:00:00Z");
        NotificationDeliveryEntity entity = new NotificationDeliveryEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "match.found",
                "en",
                "PENDING",
                null,
                0,
                created,
                null);
        assertThat(entity.getStatus()).isEqualTo("PENDING");
        assertThat(entity.getDeliveredAt()).isNull();
        assertThatThrownBy(() -> new NotificationDeliveryEntity(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "match.found",
                        "en",
                        "DELIVERED",
                        null,
                        1,
                        created,
                        null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("deliveredAt");
        assertThat(NotificationDeliveryEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
