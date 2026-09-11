package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProgressionIntegrityActionEntityMappingTest {
    @Test
    void mapsEveryIntegrityActionColumnExplicitlyAndImmutably() throws Exception {
        assertThat(ProgressionIntegrityActionEntity.class).hasAnnotation(Entity.class);
        Table table = ProgressionIntegrityActionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("progression_integrity_action");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "experienceAwardId",
                        "experience_award_id",
                        "action",
                        "action",
                        "reasonCode",
                        "reason_code",
                        "requestedBy",
                        "requested_by",
                        "approvedBy",
                        "approved_by",
                        "createdAt",
                        "created_at")
                .entrySet()) {
            Field field = ProgressionIntegrityActionEntity.class.getDeclaredField(mapping.getKey());
            Column column = field.getAnnotation(Column.class);
            assertThat(column.name()).isEqualTo(mapping.getValue());
            assertThat(column.updatable()).isFalse();
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(ProgressionIntegrityActionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
