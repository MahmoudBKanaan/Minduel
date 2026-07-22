package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class BattleRoundMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V073__create_battle_round.sql");

    @Test
    void migrationDefinesRoundAuthorityAndDeadlines() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.battle_round",
                        "battle_id uuid not null",
                        "round_number integer not null",
                        "question_version_id uuid not null",
                        "first_speaker_seat char(1) not null",
                        "unique (battle_id, round_number)",
                        "round_number between 1 and 10",
                        "answer_deadline timestamptz null",
                        "score_deadline timestamptz null",
                        "fairness_deadline timestamptz null",
                        "discussion_deadline timestamptz null",
                        "readiness_deadline timestamptz null",
                        "idx_battle_round_battle_state");
    }
}
