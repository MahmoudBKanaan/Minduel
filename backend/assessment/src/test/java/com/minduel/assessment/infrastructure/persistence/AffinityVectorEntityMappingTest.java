package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

class AffinityVectorEntityMappingTest {
    @Test
    void entityMapsRestrictedVectorArrayAndJsonColumnsExplicitly() throws Exception {
        assertThat(AffinityVectorEntity.class).hasAnnotation(Entity.class);
        Table table = AffinityVectorEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("affinity_vector");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("assessmentVersionId", "assessment_version_id");
        assertColumn("vectorVersion", "vector_version");
        assertColumn("algorithmVersion", "algorithm_version");
        assertTypedColumn("assessmentLanguage", "assessment_language", SqlTypes.CHAR);
        assertColumn("calibrationVersion", "calibration_version");
        assertTypedColumn("values", "values", SqlTypes.VECTOR);
        assertTypedColumn("confidenceValues", "confidence_values", SqlTypes.ARRAY);
        assertTypedColumn("qualityFlags", "quality_flags", SqlTypes.JSON);
        assertColumn("matchingEnabled", "matching_enabled");
        assertColumn("createdAt", "created_at");
        assertColumn("supersededAt", "superseded_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AffinityVectorEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AffinityVectorEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static void assertTypedColumn(String fieldName, String columnName, int sqlType) throws Exception {
        Field field = AffinityVectorEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
        assertThat(field.getAnnotation(JdbcTypeCode.class).value()).isEqualTo(sqlType);
    }
}
