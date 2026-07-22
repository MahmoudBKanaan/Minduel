package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class CompetitionQuestionEntityMappingTest {
    @Test
    void entityMapsCompositeIdentityAndWeightExplicitly() throws Exception {
        assertThat(CompetitionQuestionEntity.class).hasAnnotation(Entity.class);
        assertThat(CompetitionQuestionEntity.class).hasAnnotation(Immutable.class);
        assertThat(CompetitionQuestionEntity.class.getAnnotation(IdClass.class).value())
                .isEqualTo(CompetitionQuestionId.class);
        Table table = CompetitionQuestionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("competition_question");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("competitionVersionId", "competition_version_id");
        assertColumn("questionVersionId", "question_version_id");
        assertColumn("weight", "weight");
    }

    @Test
    void persistenceEntityIsNotAnApiContractOrJavaSerializationType() {
        assertThat(CompetitionQuestionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
        assertThat(CompetitionQuestionId.class.getInterfaces())
                .doesNotContain(java.io.Serializable.class);
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = CompetitionQuestionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
