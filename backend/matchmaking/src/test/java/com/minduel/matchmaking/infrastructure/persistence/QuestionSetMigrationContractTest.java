package com.minduel.matchmaking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

final class QuestionSetMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V064__question_set.sql");

    @Test
    void migrationDefinesQuestionSetWithSeedReferenceAndTenOrderedVersions() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.question_set",
                        "battle_id uuid not null",
                        "protected_seed_reference varchar(64) not null",
                        "selection_version varchar(40) not null",
                        "formula_version varchar(40) not null",
                        "question_version_ids uuid[] not null",
                        "cardinality(question_version_ids) = 10",
                        "uq_question_set_battle",
                        "protected_seed_reference ~ '^[a-f0-9]{64}$'",
                        "idx_question_set_battle",
                        "idx_question_set_seed_reference");
        assertThat(sql).contains("raw seed is never stored");
        assertThat(sql).contains("sha-256");
        assertThat(sql).doesNotContain("raw_seed bytea");
    }
}
