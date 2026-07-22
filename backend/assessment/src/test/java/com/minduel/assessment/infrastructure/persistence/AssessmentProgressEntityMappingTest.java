package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class AssessmentProgressEntityMappingTest {
    @Test
    void entityMapsEveryProgressColumnExplicitly() throws Exception {
        assertThat(AssessmentProgressEntity.class).hasAnnotation(Entity.class);
        Table table = AssessmentProgressEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("assessment_progress");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("assessmentVersionId", "assessment_version_id");
        assertColumn("status", "status");
        assertColumn("lastOrdinal", "last_ordinal");
        assertColumn("clientRevision", "client_revision");
        assertColumn("serverRevision", "server_revision");
        assertColumn("startedAt", "started_at");
        assertColumn("updatedAt", "updated_at");
        assertColumn("completedAt", "completed_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AssessmentProgressEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AssessmentProgressEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
