package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ParticipantProgressionEntityMappingTest {
    @Test
    void mapsEveryProgressionColumnExplicitly() throws Exception {
        assertThat(ParticipantProgressionEntity.class).hasAnnotation(Entity.class);
        Table table = ParticipantProgressionEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("participant_progression");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "accountId",
                        "account_id",
                        "totalExperience",
                        "total_experience",
                        "titleIndex",
                        "title_index",
                        "version",
                        "version",
                        "updatedAt",
                        "updated_at")
                .entrySet()) {
            Field field = ParticipantProgressionEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
        assertThat(ParticipantProgressionEntity.class
                        .getDeclaredField("version")
                        .getAnnotation(Version.class))
                .isNotNull();
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(ParticipantProgressionEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
