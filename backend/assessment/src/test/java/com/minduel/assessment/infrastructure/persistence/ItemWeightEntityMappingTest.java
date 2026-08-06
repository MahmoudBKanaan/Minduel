package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class ItemWeightEntityMappingTest {
    @Test
    void entityMapsCompositeKeyAndWeightExplicitly() throws Exception {
        assertThat(ItemWeightEntity.class).hasAnnotation(Entity.class).hasAnnotation(Immutable.class);
        Table table = ItemWeightEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("item_weight");
        assertThat(table.schema()).isEqualTo("minduel");
        assertThat(ItemWeightEntity.class.getDeclaredField("id").getAnnotation(EmbeddedId.class))
                .isNotNull();
        assertColumn(ItemWeightId.class, "assessmentItemId", "assessment_item_id");
        assertColumn(ItemWeightId.class, "dimensionId", "dimension_id");
        assertColumn(ItemWeightEntity.class, "weight", "weight");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(ItemWeightEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(Class<?> type, String fieldName, String columnName) throws Exception {
        Field field = type.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
