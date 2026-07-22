package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MagicLinkEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(MagicLinkEntity.class).hasAnnotation(Entity.class);
        Table table = MagicLinkEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("magic_link");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("emailLookupHash", "email_lookup_hash");
        assertColumn("emailCiphertext", "email_ciphertext");
        assertColumn("tokenHash", "token_hash");
        assertColumn("requestedAt", "requested_at");
        assertColumn("expiresAt", "expires_at");
        assertColumn("redeemedAt", "redeemed_at");
        assertColumn("requestIpHash", "request_ip_hash");
        assertColumn("language", "language");
    }

    @Test
    void secretMaterialIsDefensivelyCopied() {
        byte[] lookup = {1};
        byte[] ciphertext = {2};
        byte[] token = {3};
        byte[] ip = {4};
        Instant requestedAt = Instant.parse("2026-07-18T12:00:00Z");
        MagicLinkEntity entity = new MagicLinkEntity(
                UUID.randomUUID(),
                lookup,
                ciphertext,
                token,
                requestedAt,
                requestedAt.plusSeconds(600),
                ip,
                "en");

        lookup[0] = 9;
        ciphertext[0] = 9;
        token[0] = 9;
        ip[0] = 9;

        assertThat(entity.getEmailLookupHash()).containsExactly(1);
        assertThat(entity.getEmailCiphertext()).containsExactly(2);
        assertThat(entity.getTokenHash()).containsExactly(3);
        assertThat(entity.getRequestIpHash()).containsExactly(4);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(MagicLinkEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(MagicLinkEntity.class.getPackageName()).doesNotContain(".api");
        assertThat(MagicLinkEntity.class.getDeclaredFields())
                .extracting(Field::getName)
                .doesNotContain("email", "token", "requestIp");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = MagicLinkEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
