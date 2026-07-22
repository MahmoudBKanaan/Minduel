package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class CompetitionEntityMappingTest {
    @Test
    void entityMapsEveryCompetitionIdentityColumnExplicitly() throws Exception {
        assertThat(CompetitionEntity.class).hasAnnotation(Entity.class);
        Table table = CompetitionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("competition");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("stableKey", "stable_key");
        assertColumn("createdAt", "created_at");
        assertColumn("retiredAt", "retired_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(CompetitionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = CompetitionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
