package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class BattleEntityMappingTest {
    @Test
    void entityMapsEveryAuthoritativeBattleColumnExplicitly() throws Exception {
        assertThat(BattleEntity.class).hasAnnotation(Entity.class);
        Table table = BattleEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("battle");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("matchReservationId", "match_reservation_id");
        assertColumn("language", "language");
        assertColumn("competitionVersionId", "competition_version_id");
        assertColumn("state", "state");
        assertColumn("currentRound", "current_round");
        assertColumn("sequence", "sequence");
        assertColumn("version", "version");
        assertColumn("battleRuleVersion", "battle_rule_version");
        assertColumn("scoringRuleVersion", "scoring_rule_version");
        assertColumn("progressionRuleVersion", "progression_rule_version");
        assertColumn("createdAt", "created_at");
        assertColumn("startedAt", "started_at");
        assertColumn("completedAt", "completed_at");
        assertColumn("terminationReason", "termination_reason");
        assertThat(field("version").getAnnotation(Version.class)).isNotNull();
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(BattleEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        assertThat(field(fieldName).getAnnotation(Column.class).name()).isEqualTo(columnName);
    }

    private static Field field(String name) throws NoSuchFieldException {
        return BattleEntity.class.getDeclaredField(name);
    }
}
