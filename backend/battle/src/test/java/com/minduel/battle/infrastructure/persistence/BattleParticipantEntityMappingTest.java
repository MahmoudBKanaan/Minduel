package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class BattleParticipantEntityMappingTest {
    @Test
    void entityMapsEveryParticipantColumnExplicitly() throws Exception {
        assertThat(BattleParticipantEntity.class).hasAnnotation(Entity.class);
        Table table = BattleParticipantEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("battle_participant");
        assertThat(table.schema()).isEqualTo("minduel");
        assertColumn("id", "id");
        assertColumn("battleId", "battle_id");
        assertColumn("accountId", "account_id");
        assertColumn("seat", "seat");
        assertColumn("publicAliasSnapshot", "public_alias_snapshot");
        assertColumn("avatarSnapshot", "avatar_snapshot");
        assertColumn("connected", "connected");
        assertColumn("joinedAt", "joined_at");
        assertColumn("leftAt", "left_at");
    }

    @Test
    void persistenceEntityIsNotAnApiContract() {
        assertThat(BattleParticipantEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }

    private static void assertColumn(String fieldName, String columnName) throws Exception {
        Field field = BattleParticipantEntity.class.getDeclaredField(fieldName);
        assertThat(field.getAnnotation(Column.class).name()).isEqualTo(columnName);
    }
}
