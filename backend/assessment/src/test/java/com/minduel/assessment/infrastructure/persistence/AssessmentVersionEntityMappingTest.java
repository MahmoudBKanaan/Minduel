package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class AssessmentVersionEntityMappingTest {
    @Test
    void entityMapsEveryAssessmentVersionColumnExplicitly() throws Exception {
        assertThat(AssessmentVersionEntity.class).hasAnnotation(Entity.class);
        Table table = AssessmentVersionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("assessment_version");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("semanticVersion", "semantic_version");
        assertColumn("lifecycle", "lifecycle");
        assertColumn("expectedItems", "expected_items");
        assertColumn("algorithmVersion", "algorithm_version");
        assertColumn("contentHash", "content_hash");
        assertColumn("approvedBy", "approved_by");
        assertColumn("publishedAt", "published_at");
        assertColumn("createdAt", "created_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AssessmentVersionEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AssessmentVersionEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AssessmentVersionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
