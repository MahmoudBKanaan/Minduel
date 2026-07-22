package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class ContentBoundaryEntityMappingTest {
    @Test
    void entityMapsEveryContentBoundaryColumnExplicitly() throws Exception {
        assertThat(ContentBoundaryEntity.class).hasAnnotation(Entity.class);
        Table table = ContentBoundaryEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("content_boundary");
        assertThat(table.schema()).isEqualTo("minduel");

        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("boundaryCode", "boundary_code");
        assertColumn("excluded", "excluded");
        assertColumn("updatedAt", "updated_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(ContentBoundaryEntity.class.getPackageName()).endsWith(".infrastructure.persistence");
        assertThat(ContentBoundaryEntity.class.getPackageName()).doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = ContentBoundaryEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
