package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BattleRoundEntityMappingTest {
    @Test
    void mapsEveryRoundColumnExplicitly() throws Exception {
        assertThat(BattleRoundEntity.class).hasAnnotation(Entity.class);
        Table table = BattleRoundEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("battle_round");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("battleId", "battle_id"),
                        Map.entry("roundNumber", "round_number"),
                        Map.entry("questionVersionId", "question_version_id"),
                        Map.entry("firstSpeakerSeat", "first_speaker_seat"),
                        Map.entry("state", "state"),
                        Map.entry("startedAt", "started_at"),
                        Map.entry("completedAt", "completed_at"),
                        Map.entry("answerDeadline", "answer_deadline"),
                        Map.entry("scoreDeadline", "score_deadline"),
                        Map.entry("fairnessDeadline", "fairness_deadline"),
                        Map.entry("discussionDeadline", "discussion_deadline"),
                        Map.entry("readinessDeadline", "readiness_deadline"))
                .entrySet()) {
            Field field = BattleRoundEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsConfinedToPersistenceLayer() {
        assertThat(BattleRoundEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
