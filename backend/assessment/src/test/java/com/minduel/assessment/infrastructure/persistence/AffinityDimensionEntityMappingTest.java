package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class AffinityDimensionEntityMappingTest {
    @Test
    void entityMapsEveryDimensionCatalogueColumnExplicitly() throws Exception {
        assertThat(AffinityDimensionEntity.class).hasAnnotation(Entity.class).hasAnnotation(Immutable.class);
        Table table = AffinityDimensionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("affinity_dimension");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("stableKey", "stable_key");
        assertColumn("groupKey", "group_key");
        assertColumn("lowPoleKey", "low_pole_key");
        assertColumn("highPoleKey", "high_pole_key");
        assertColumn("version", "version");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(AffinityDimensionEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(AffinityDimensionEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = AffinityDimensionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
