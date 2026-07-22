package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeviceEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(DeviceEntity.class).hasAnnotation(Entity.class);
        Table table = DeviceEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("device");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("displayName", "display_name");
        assertColumn("platform", "platform");
        assertColumn("appVersion", "app_version");
        assertColumn("riskState", "risk_state");
        assertColumn("createdAt", "created_at");
        assertColumn("lastSeenAt", "last_seen_at");
        assertColumn("revokedAt", "revoked_at");
    }

    @Test
    void deviceTimeCannotMoveBackwards() {
        Instant createdAt = Instant.parse("2026-07-18T12:00:00Z");
        DeviceEntity device = new DeviceEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Phone",
                "ANDROID",
                "1.0.0",
                "NORMAL",
                createdAt,
                createdAt);

        assertThatThrownBy(() -> device.recordSeen(createdAt.minusSeconds(1), "1.0.1"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(DeviceEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(DeviceEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = DeviceEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
