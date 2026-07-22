package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BattleResultEntityMappingTest {
    @Test
    void mapsEveryResultColumnExplicitlyAndImmutably() throws Exception {
        assertThat(BattleResultEntity.class).hasAnnotation(Entity.class);
        Table table = BattleResultEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("battle_result");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("battleId", "battle_id"),
                        Map.entry("outcome", "outcome"),
                        Map.entry("finalisedAt", "finalised_at"),
                        Map.entry("ruleVersion", "rule_version"),
                        Map.entry("accountARaw", "account_a_raw"),
                        Map.entry("accountBRaw", "account_b_raw"),
                        Map.entry("accountAStrikes", "account_a_strikes"),
                        Map.entry("accountBStrikes", "account_b_strikes"),
                        Map.entry("accountAPenalty", "account_a_penalty"),
                        Map.entry("accountBPenalty", "account_b_penalty"),
                        Map.entry("accountAAdjusted", "account_a_adjusted"),
                        Map.entry("accountBAdjusted", "account_b_adjusted"),
                        Map.entry("winnerAccountId", "winner_account_id"))
                .entrySet()) {
            Field field = BattleResultEntity.class.getDeclaredField(mapping.getKey());
            Column column = field.getAnnotation(Column.class);
            assertThat(column.name()).isEqualTo(mapping.getValue());
            assertThat(column.updatable()).isFalse();
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(BattleResultEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
