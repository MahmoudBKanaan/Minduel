package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PeerScoreMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V075__create_peer_score.sql");

    @Test
    void definesImmutableScoreIdentityAndRevealRules() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.peer_score",
                        "score smallint not null",
                        "score between 0 and 10",
                        "scorer_participant_id <> recipient_participant_id",
                        "unique (battle_id, battle_round_id, scorer_participant_id)",
                        "unique (client_command_id)",
                        "idx_peer_score_recipient_round",
                        "idx_peer_score_battle_reveal");
    }
}
