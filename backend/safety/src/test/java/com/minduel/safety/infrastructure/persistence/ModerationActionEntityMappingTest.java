package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModerationActionEntityMappingTest {
    @Test
    void mapsEveryActionColumnExplicitlyAndImmutably() throws Exception {
        assertThat(ModerationActionEntity.class).hasAnnotation(Entity.class);
        Table table = ModerationActionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("moderation_action");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "caseId",
                        "case_id",
                        "targetAccountId",
                        "target_account_id",
                        "actionType",
                        "action_type",
                        "reasonCode",
                        "reason_code",
                        "startsAt",
                        "starts_at",
                        "endsAt",
                        "ends_at",
                        "actorId",
                        "actor_id",
                        "createdAt",
                        "created_at")
                .entrySet()) {
            Field field = ModerationActionEntity.class.getDeclaredField(mapping.getKey());
            Column column = field.getAnnotation(Column.class);
            assertThat(column.name()).isEqualTo(mapping.getValue());
            assertThat(column.updatable()).isFalse();
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(ModerationActionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
