package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class ConsistencyPairEntityMappingTest {
    @Test
    void entityMapsEveryConsistencyPairColumnExplicitly() throws Exception {
        assertThat(ConsistencyPairEntity.class).hasAnnotation(Entity.class).hasAnnotation(Immutable.class);
        Table table = ConsistencyPairEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("consistency_pair");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("assessmentVersionId", "assessment_version_id");
        assertColumn("firstItemId", "first_item_id");
        assertColumn("secondItemId", "second_item_id");
        assertColumn("relation", "relation");
        assertColumn("weight", "weight");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(ConsistencyPairEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = ConsistencyPairEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
