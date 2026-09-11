package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExperienceAwardEntityMappingTest {
    @Test
    void mapsEveryAwardColumnExplicitly() throws Exception {
        assertThat(ExperienceAwardEntity.class).hasAnnotation(Entity.class);
        Table table = ExperienceAwardEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("experience_award");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "battleId",
                        "battle_id",
                        "accountId",
                        "account_id",
                        "amount",
                        "amount",
                        "previousTotal",
                        "previous_total",
                        "newTotal",
                        "new_total",
                        "status",
                        "status",
                        "ruleVersion",
                        "rule_version",
                        "createdAt",
                        "created_at",
                        "appliedAt",
                        "applied_at")
                .entrySet()) {
            Field field = ExperienceAwardEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(ExperienceAwardEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
