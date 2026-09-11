package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AppealEntityMappingTest {
    @Test
    void mapsEveryAppealColumnExplicitly() throws Exception {
        assertThat(AppealEntity.class).hasAnnotation(Entity.class);
        Table table = AppealEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("appeal");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "moderationActionId",
                        "moderation_action_id",
                        "appellantAccountId",
                        "appellant_account_id",
                        "statementCiphertext",
                        "statement_ciphertext",
                        "state",
                        "state",
                        "reviewerId",
                        "reviewer_id",
                        "submittedAt",
                        "submitted_at",
                        "decidedAt",
                        "decided_at",
                        "decision",
                        "decision")
                .entrySet()) {
            Field field = AppealEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void ciphertextIsDefensivelyCopiedAndEntityIsNotAnApiContract() {
        byte[] statement = {1, 2, 3};
        AppealEntity entity = new AppealEntity(
                java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(),
                java.util.UUID.randomUUID(),
                statement,
                "SUBMITTED",
                null,
                java.time.Instant.EPOCH,
                null,
                null);
        statement[0] = 9;
        assertThat(entity.getStatementCiphertext()).containsExactly(1, 2, 3);
        assertThat(AppealEntity.class.getPackageName()).doesNotContain(".api");
    }
}
