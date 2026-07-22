package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionEntityMappingTest {
    @Test
    void entityMapsEverySessionColumnExplicitly() throws Exception {
        assertThat(SessionEntity.class).hasAnnotation(Entity.class);
        Table table = SessionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("session");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("deviceId", "device_id");
        assertColumn("tokenFamilyId", "token_family_id");
        assertColumn("refreshTokenHash", "refresh_token_hash");
        assertColumn("previousHash", "previous_hash");
        assertColumn("issuedAt", "issued_at");
        assertColumn("expiresAt", "expires_at");
        assertColumn("rotatedAt", "rotated_at");
        assertColumn("revokedAt", "revoked_at");
        assertColumn("reuseDetectedAt", "reuse_detected_at");
    }

    @Test
    void tokenHashesAreDefensivelyCopied() {
        byte[] source = {4, 5, 6};
        Instant issuedAt = Instant.parse("2026-07-18T12:00:00Z");
        SessionEntity session = new SessionEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                source,
                issuedAt,
                issuedAt.plusSeconds(3600));

        source[0] = 0;
        byte[] returned = session.getRefreshTokenHash();
        returned[1] = 0;

        assertThat(session.getRefreshTokenHash()).containsExactly(4, 5, 6);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(SessionEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(SessionEntity.class.getPackageName()).doesNotContain(".api");
        assertThat(SessionEntity.class.getDeclaredFields())
                .extracting(Field::getName)
                .doesNotContain("refreshToken", "previousToken");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = SessionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
