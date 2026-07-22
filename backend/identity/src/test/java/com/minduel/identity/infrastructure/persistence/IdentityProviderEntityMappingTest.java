package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityProviderEntityMappingTest {
    @Test
    void entityMapsEveryColumnExplicitlyInMinduelSchema() throws Exception {
        assertThat(IdentityProviderEntity.class).hasAnnotation(Entity.class);
        Table table = IdentityProviderEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("identity_provider");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("issuer", "issuer");
        assertColumn("subject", "subject");
        assertColumn("emailCiphertext", "email_ciphertext");
        assertColumn("emailVerified", "email_verified");
        assertColumn("createdAt", "created_at");
    }

    @Test
    void encryptedEmailBytesAreDefensivelyCopied() {
        byte[] source = {1, 2, 3};
        IdentityProviderEntity entity = new IdentityProviderEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "https://issuer.example",
                "provider-subject",
                source,
                true,
                Instant.parse("2026-07-18T12:00:00Z"));

        source[0] = 9;
        byte[] returned = entity.getEmailCiphertext();
        returned[1] = 9;

        assertThat(entity.getEmailCiphertext()).containsExactly(1, 2, 3);
    }

    @Test
    void persistenceEntityCannotBeMistakenForAnApiContract() {
        assertThat(IdentityProviderEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(IdentityProviderEntity.class.getPackageName()).doesNotContain(".api");
        assertThat(IdentityProviderEntity.class.getDeclaredFields())
                .extracting(Field::getName)
                .doesNotContain("email", "emailPlaintext");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = IdentityProviderEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
