package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModerationCaseEntityMappingTest {
    @Test
    void mapsEveryCaseColumnExplicitlyWithOptimisticVersion() throws Exception {
        assertThat(ModerationCaseEntity.class).hasAnnotation(Entity.class);
        Table table = ModerationCaseEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("moderation_case");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "primaryReportId",
                        "primary_report_id",
                        "assignedTo",
                        "assigned_to",
                        "state",
                        "state",
                        "priority",
                        "priority",
                        "version",
                        "version",
                        "openedAt",
                        "opened_at",
                        "dueAt",
                        "due_at",
                        "closedAt",
                        "closed_at")
                .entrySet()) {
            Field field = ModerationCaseEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
        assertThat(ModerationCaseEntity.class.getDeclaredField("version").getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(ModerationCaseEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
