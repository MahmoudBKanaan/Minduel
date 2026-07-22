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

class CompetitionLocalisationEntityMappingTest {
    @Test
    void entityMapsEveryLocalisationColumnExplicitly() throws Exception {
        assertThat(CompetitionLocalisationEntity.class).hasAnnotation(Entity.class);
        assertThat(CompetitionLocalisationEntity.class).hasAnnotation(Immutable.class);
        Table table = CompetitionLocalisationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("competition_localisation");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("competitionVersionId", "competition_version_id");
        assertColumn("title", "title");
        assertColumn("description", "description");
        assertColumn("examples", "examples");
        assertColumn("warnings", "warnings");
        assertColumn("searchDocument", "search_document");
        assertThat(field("examples").getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.JSON);
        assertThat(field("warnings").getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.JSON);
        Column search = field("searchDocument").getAnnotation(Column.class);
        assertThat(search.insertable()).isFalse();
        assertThat(search.updatable()).isFalse();
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(CompetitionLocalisationEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        assertThat(field(fieldName).getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return CompetitionLocalisationEntity.class.getDeclaredField(name);
    }
}
