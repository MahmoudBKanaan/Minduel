package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class AssessmentItemEntityMappingTest {
    @Test
    void entityMapsEveryAssessmentItemColumnExplicitly() throws Exception {
        assertThat(AssessmentItemEntity.class).hasAnnotation(Entity.class).hasAnnotation(Immutable.class);
        Table table = AssessmentItemEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("assessment_item");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("assessmentVersionId", "assessment_version_id");
        assertColumn("stableKey", "stable_key");
        assertColumn("ordinal", "ordinal");
        assertColumn("reverseKey", "reverse_key");
        assertColumn("itemQuality", "item_quality");
        assertColumn("lifecycle", "lifecycle");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AssessmentItemEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AssessmentItemEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AssessmentItemEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
