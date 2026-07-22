package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class QuestionExposureMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V060__create_question_exposure.sql");

    @Test
    void migrationDefinesAppendOnlyQuestionExposureHistory() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.question_exposure",
                        "id uuid primary key",
                        "account_id uuid not null",
                        "question_version_id uuid not null",
                        "battle_id uuid not null",
                        "exposed_at timestamptz not null",
                        "references minduel.account (id) on delete restrict",
                        "references minduel.question_version (id) on delete restrict",
                        "unique (account_id, question_version_id, battle_id)",
                        "idx_question_exposure_account_exposed");
    }
}
