package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

class QuestionExposureEntityMappingTest {
    @Test
    void entityMapsEveryExposureColumnExplicitly() throws Exception {
        assertThat(QuestionExposureEntity.class).hasAnnotation(Entity.class);
        assertThat(QuestionExposureEntity.class).hasAnnotation(Immutable.class);
        Table table = QuestionExposureEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("question_exposure");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("accountId", "account_id");
        assertColumn("questionVersionId", "question_version_id");
        assertColumn("battleId", "battle_id");
        assertColumn("exposedAt", "exposed_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(QuestionExposureEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = QuestionExposureEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
