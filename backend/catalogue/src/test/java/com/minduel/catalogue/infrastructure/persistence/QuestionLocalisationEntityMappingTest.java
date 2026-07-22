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

class QuestionLocalisationEntityMappingTest {
    @Test
    void entityMapsEveryLocalisationColumnExplicitly() throws Exception {
        assertThat(QuestionLocalisationEntity.class).hasAnnotation(Entity.class);
        assertThat(QuestionLocalisationEntity.class).hasAnnotation(Immutable.class);
        Table table = QuestionLocalisationEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("question_localisation");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("questionVersionId", "question_version_id");
        assertColumn("wording", "wording");
        assertColumn("explanation", "explanation");
        assertColumn("tags", "tags");
        assertThat(field("tags").getAnnotation(JdbcTypeCode.class).value()).isEqualTo(SqlTypes.JSON);
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(QuestionLocalisationEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        assertThat(field(fieldName).getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return QuestionLocalisationEntity.class.getDeclaredField(name);
    }
}
