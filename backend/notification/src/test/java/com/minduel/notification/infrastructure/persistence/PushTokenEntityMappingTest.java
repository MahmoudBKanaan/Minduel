package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PushTokenEntityMappingTest {
    @Test
    void mapsEveryPushTokenColumnExplicitly() throws Exception {
        assertThat(PushTokenEntity.class).hasAnnotation(Entity.class);
        Table table = PushTokenEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("push_token");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("accountId", "account_id"),
                        Map.entry("deviceId", "device_id"),
                        Map.entry("provider", "provider"),
                        Map.entry("tokenCiphertext", "token_ciphertext"),
                        Map.entry("tokenLookupHash", "token_lookup_hash"),
                        Map.entry("appVersion", "app_version"),
                        Map.entry("createdAt", "created_at"),
                        Map.entry("lastUsedAt", "last_used_at"),
                        Map.entry("invalidatedAt", "invalidated_at"))
                .entrySet()) {
            Field field = PushTokenEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void ciphertextIsDefensivelyCopiedAndEntityIsNotAnApiContract() {
        byte[] ciphertext = {1, 2, 3};
        byte[] lookup = {4, 5, 6};
        Instant created = Instant.parse("2026-07-18T12:00:00Z");
        PushTokenEntity entity = new PushTokenEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "FCM",
                ciphertext,
                lookup,
                "1.0.0",
                created,
                created,
                null);
        ciphertext[0] = 9;
        lookup[0] = 9;
        assertThat(entity.getTokenCiphertext()).containsExactly(1, 2, 3);
        assertThat(entity.getTokenLookupHash()).containsExactly(4, 5, 6);
        assertThat(PushTokenEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
