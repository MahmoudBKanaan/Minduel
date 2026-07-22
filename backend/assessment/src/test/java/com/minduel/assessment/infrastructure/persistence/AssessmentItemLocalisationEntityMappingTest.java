package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class AssessmentItemLocalisationEntityMappingTest {
    @Test
    void entityMapsEveryLocalisationColumnExplicitly() throws Exception {
        assertThat(AssessmentItemLocalisationEntity.class)
                .hasAnnotation(Entity.class)
                .hasAnnotation(Immutable.class);
        Table table = AssessmentItemLocalisationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("assessment_item_localisation");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("assessmentItemId", "assessment_item_id");
        assertColumn("language", "language");
        assertColumn("wording", "wording");
        assertColumn("optionA", "option_a");
        assertColumn("optionB", "option_b");
        assertColumn("wordingHash", "wording_hash");
        assertColumn("reviewedBy", "reviewed_by");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AssessmentItemLocalisationEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AssessmentItemLocalisationEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
