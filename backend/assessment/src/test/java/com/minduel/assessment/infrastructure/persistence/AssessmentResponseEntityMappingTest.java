package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class AssessmentResponseEntityMappingTest {
    @Test
    void entityMapsEveryResponseColumnExplicitly() throws Exception {
        assertThat(AssessmentResponseEntity.class).hasAnnotation(Entity.class);
        Table table = AssessmentResponseEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("assessment_response");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("progressId", "progress_id");
        assertColumn("itemId", "item_id");
        assertColumn("answer", "answer");
        assertColumn("clientCommandId", "client_command_id");
        assertColumn("answeredAt", "answered_at");
        assertColumn("updatedAt", "updated_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AssessmentResponseEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AssessmentResponseEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
