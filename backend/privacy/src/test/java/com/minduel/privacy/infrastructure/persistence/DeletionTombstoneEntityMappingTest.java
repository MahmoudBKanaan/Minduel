package com.minduel.privacy.infrastructure.persistence;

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

class DeletionTombstoneEntityMappingTest {
    @Test
    void mapsEveryTombstoneColumnExplicitly() throws Exception {
        assertThat(DeletionTombstoneEntity.class).hasAnnotation(Entity.class);
        Table table = DeletionTombstoneEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("deletion_tombstone");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "accountHash", "account_hash",
                        "sourceRequestId", "source_request_id",
                        "createdAt", "created_at",
                        "expiresAt", "expires_at",
                        "reason", "reason")
                .entrySet()) {
            Field field = DeletionTombstoneEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void copiesHashDefensivelyAndIsNotAnApiContract() {
        byte[] hash = new byte[32];
        for (int i = 0; i < hash.length; i++) {
            hash[i] = (byte) i;
        }
        Instant created = Instant.parse("2026-07-18T12:00:00Z");
        DeletionTombstoneEntity entity = new DeletionTombstoneEntity(
                UUID.randomUUID(), hash, UUID.randomUUID(), created, null, "LAWFUL_BAN");
        hash[0] = 99;
        assertThat(entity.getAccountHash()[0]).isEqualTo((byte) 0);
        assertThatThrownBy(() -> new DeletionTombstoneEntity(
                        UUID.randomUUID(), new byte[8], UUID.randomUUID(), created, null, "LAWFUL_BAN"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("accountHash");
        assertThat(DeletionTombstoneEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
