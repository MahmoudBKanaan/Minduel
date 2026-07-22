package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AnswerTurnEntityMappingTest {
    @Test
    void mapsEveryAnswerTurnColumnExplicitly() throws Exception {
        assertThat(AnswerTurnEntity.class).hasAnnotation(Entity.class);
        Table table = AnswerTurnEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("answer_turn");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id", "id",
                        "battleRoundId", "battle_round_id",
                        "speakerParticipantId", "speaker_participant_id",
                        "ordinal", "ordinal",
                        "state", "state",
                        "startedAt", "started_at",
                        "completedAt", "completed_at",
                        "timedOut", "timed_out")
                .entrySet()) {
            Field field = AnswerTurnEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsConfinedToPersistenceLayer() {
        assertThat(AnswerTurnEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
