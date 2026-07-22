package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class CompetitionVersionEntityMappingTest {
    @Test
    void entityMapsEveryGovernedVersionColumnExplicitly() throws Exception {
        assertThat(CompetitionVersionEntity.class).hasAnnotation(Entity.class);
        Table table = CompetitionVersionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("competition_version");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("competitionId", "competition_id");
        assertColumn("version", "version");
        assertColumn("language", "language");
        assertColumn("lifecycle", "lifecycle");
        assertColumn("difficulty", "difficulty");
        assertColumn("durationMinutes", "duration_minutes");
        assertColumn("safetyClass", "safety_class");
        assertColumn("contentHash", "content_hash");
        assertColumn("authorId", "author_id");
        assertColumn("approverId", "approver_id");
        assertColumn("activatedAt", "activated_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(CompetitionVersionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = CompetitionVersionEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
