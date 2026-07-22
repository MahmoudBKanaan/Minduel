package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BattleStateEventEntityMappingTest {
    @Test
    void mapsEveryEventColumnExplicitly() throws Exception {
        assertThat(BattleStateEventEntity.class).hasAnnotation(Entity.class);
        Table table = BattleStateEventEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("battle_state_event");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "battleId",
                        "battle_id",
                        "sequence",
                        "sequence",
                        "eventType",
                        "event_type",
                        "payloadJson",
                        "payload_json",
                        "occurredAt",
                        "occurred_at",
                        "correlationId",
                        "correlation_id")
                .entrySet()) {
            Field field = BattleStateEventEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(BattleStateEventEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
