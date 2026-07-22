package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AnswerTurnMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V074__create_answer_turn.sql");

    @Test
    void definesTurnOwnershipOrdinalAndLifecycleConstraints() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.answer_turn",
                        "battle_round_id uuid not null",
                        "speaker_participant_id uuid not null",
                        "ordinal smallint not null",
                        "unique (battle_round_id, ordinal)",
                        "ordinal in (1, 2)",
                        "timed_out boolean not null default false",
                        "idx_answer_turn_speaker_state");
    }
}
