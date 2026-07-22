package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

class CompetitionVectorEntityMappingTest {
    @Test
    void entityMapsAllColumnsAndVectorTypeExplicitly() throws Exception {
        assertThat(CompetitionVectorEntity.class).hasAnnotation(Entity.class);
        assertThat(CompetitionVectorEntity.class).hasAnnotation(Immutable.class);
        Table table = CompetitionVectorEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("competition_vector");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("competitionVersionId", "competition_version_id");
        assertColumn("values", "values");
        assertColumn("algorithmVersion", "algorithm_version");
        assertThat(field("values").getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.VECTOR);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(CompetitionVectorEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        assertThat(field(fieldName).getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return CompetitionVectorEntity.class.getDeclaredField(name);
    }
}
