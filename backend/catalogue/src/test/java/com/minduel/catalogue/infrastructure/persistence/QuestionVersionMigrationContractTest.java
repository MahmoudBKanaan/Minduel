package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class QuestionVersionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V056__create_question_version.sql");

    @Test
    void migrationDefinesGovernedBilingualQuestionVersions() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.question_version",
                        "question_id uuid not null",
                        "version int not null",
                        "language char(2) not null",
                        "difficulty varchar(20) not null",
                        "safety_class varchar(30) not null",
                        "scoring_guidance text not null",
                        "source_ref varchar(255) not null",
                        "licence_ref varchar(255) not null",
                        "content_hash char(64) not null",
                        "unique (question_id, version, language)",
                        "author_id <> approver_id",
                        "language in ('en', 'ar')",
                        "idx_question_version_lifecycle_language");
    }
}
