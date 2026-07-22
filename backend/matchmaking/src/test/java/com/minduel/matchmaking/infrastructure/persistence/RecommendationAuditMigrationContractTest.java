package com.minduel.matchmaking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

final class RecommendationAuditMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V063__recommendation_audit.sql");

    @Test
    void migrationDefinesRecommendationAuditWithPairOptionsScoresAndTimestamps() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.recommendation_audit",
                        "id uuid primary key",
                        "match_id uuid not null",
                        "account_a_id uuid not null",
                        "account_b_id uuid not null",
                        "option_competition_version_ids uuid[] not null",
                        "score_components jsonb not null",
                        "algorithm_version varchar(40) not null",
                        "selection_version varchar(40) not null",
                        "selected_competition_version_id uuid null",
                        "created_at timestamptz not null",
                        "selected_at timestamptz null",
                        "account_a_id < account_b_id",
                        "cardinality(option_competition_version_ids) between 1 and 4",
                        "idx_recommendation_audit_match",
                        "idx_recommendation_audit_pair_created");
        assertThat(sql).contains("never stores affinity vectors", "question-selection seeds");
    }
}
