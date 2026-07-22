package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class QuestionVersionEntityMappingTest {
    @Test
    void entityMapsEveryGovernedQuestionVersionColumnExplicitly() throws Exception {
        assertThat(QuestionVersionEntity.class).hasAnnotation(Entity.class);
        Table table = QuestionVersionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("question_version");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("questionId", "question_id");
        assertColumn("version", "version");
        assertColumn("language", "language");
        assertColumn("lifecycle", "lifecycle");
        assertColumn("difficulty", "difficulty");
        assertColumn("safetyClass", "safety_class");
        assertColumn("scoringGuidance", "scoring_guidance");
        assertColumn("sourceRef", "source_ref");
        assertColumn("licenceRef", "licence_ref");
        assertColumn("contentHash", "content_hash");
        assertColumn("authorId", "author_id");
        assertColumn("approverId", "approver_id");
        assertColumn("activatedAt", "activated_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(QuestionVersionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = QuestionVersionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
