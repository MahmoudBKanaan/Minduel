package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FairnessResponseEntityMappingTest {
    @Test
    void mapsEveryColumnExplicitly() throws Exception {
        assertThat(FairnessResponseEntity.class).hasAnnotation(Entity.class);
        Table table = FairnessResponseEntity.class.getAnnotation(Table.class);
        assertThat(table.name()).isEqualTo("fairness_response");
        assertThat(table.schema()).isEqualTo("minduel");
        for (Map.Entry<String, String> mapping : Map.of(
                        "id",
                        "id",
                        "peerScoreId",
                        "peer_score_id",
                        "recipientParticipantId",
                        "recipient_participant_id",
                        "response",
                        "response",
                        "clientCommandId",
                        "client_command_id",
                        "submittedAt",
                        "submitted_at",
                        "strikeGenerated",
                        "strike_generated")
                .entrySet()) {
            Field field = FairnessResponseEntity.class.getDeclaredField(mapping.getKey());
            assertThat(field.getAnnotation(Column.class).name()).isEqualTo(mapping.getValue());
        }
    }

    @Test
    void entityIsNotAnApiContract() {
        assertThat(FairnessResponseEntity.class.getPackageName())
                .endsWith(".infrastructure.persistence")
                .doesNotContain(".api");
    }
}
