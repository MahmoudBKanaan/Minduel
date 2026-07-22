package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PeerScoreEntityMappingTest {
    @Test
    void mapsEveryPeerScoreColumnExplicitly() throws Exception {
        assertThat(PeerScoreEntity.class).hasAnnotation(Entity.class);
        Table table = PeerScoreEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("peer_score");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.ofEntries(
                        Map.entry("id", "id"),
                        Map.entry("battleId", "battle_id"),
                        Map.entry("battleRoundId", "battle_round_id"),
                        Map.entry("answerTurnId", "answer_turn_id"),
                        Map.entry("scorerParticipantId", "scorer_participant_id"),
                        Map.entry("recipientParticipantId", "recipient_participant_id"),
                        Map.entry("score", "score"),
                        Map.entry("clientCommandId", "client_command_id"),
                        Map.entry("submittedAt", "submitted_at"),
                        Map.entry("lockedAt", "locked_at"),
                        Map.entry("revealedAt", "revealed_at"))
                .entrySet()) {
            Field field = PeerScoreEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(PeerScoreEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
