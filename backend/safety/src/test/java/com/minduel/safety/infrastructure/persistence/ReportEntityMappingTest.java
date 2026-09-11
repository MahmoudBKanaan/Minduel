package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportEntityMappingTest {
    @Test
    void mapsEveryReportColumnExplicitly() throws Exception {
        assertThat(ReportEntity.class).hasAnnotation(Entity.class);
        Table table = ReportEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("report");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "reporterAccountId",
                        "reporter_account_id",
                        "targetAccountId",
                        "target_account_id",
                        "battleId",
                        "battle_id",
                        "reasonCode",
                        "reason_code",
                        "noteCiphertext",
                        "note_ciphertext",
                        "severity",
                        "severity",
                        "status",
                        "status",
                        "createdAt",
                        "created_at")
                .entrySet()) {
            Field field = ReportEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityDoesNotExposeMutableCiphertextOrApiTypes() {
        byte[] ciphertext = {1, 2, 3};
        ReportEntity entity = new ReportEntity(
                java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(),
                null,
                "ABUSE",
                ciphertext,
                "HIGH",
                "SUBMITTED",
                java.time.Instant.EPOCH);
        ciphertext[0] = 9;
        assertThat(entity.getNoteCiphertext()).containsExactly(1, 2, 3);
        assertThat(ReportEntity.class.getPackageName()).doesNotContain(".api");
    }
}
