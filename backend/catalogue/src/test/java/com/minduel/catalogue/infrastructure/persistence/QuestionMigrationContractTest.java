package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class QuestionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V055__create_question.sql");

    @Test
    void migrationDefinesStableRetirableQuestionIdentity() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.question",
                        "id uuid primary key",
                        "stable_key varchar(100) not null",
                        "created_at timestamptz not null",
                        "retired_at timestamptz null",
                        "unique (stable_key)",
                        "ck_question_stable_key_not_blank",
                        "ck_question_retired_after_created",
                        "idx_question_active_created");
    }
}
