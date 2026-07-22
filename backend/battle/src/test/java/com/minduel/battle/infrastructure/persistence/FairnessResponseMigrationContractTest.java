package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class FairnessResponseMigrationContractTest {
    @Test
    void definesFinalResponseAndStrikeRules() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V076__create_fairness_response.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.fairness_response",
                        "unique (peer_score_id)",
                        "response in ('fair', 'unfair', 'no_response')",
                        "not strike_generated or response = 'unfair'",
                        "uq_fairness_response_client_command",
                        "idx_fairness_response_recipient_submitted");
    }
}
