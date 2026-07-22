package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class QuestionLocalisationMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V057__create_question_localisation.sql");

    @Test
    void migrationDefinesPlainTextQuestionLocalisation() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.question_localisation",
                        "question_version_id uuid primary key",
                        "wording text not null",
                        "explanation text null",
                        "tags jsonb not null",
                        "references minduel.question_version (id) on delete restrict",
                        "ck_question_localisation_wording_nonempty",
                        "ck_question_localisation_tags_array",
                        "ck_question_localisation_wording_no_html",
                        "ck_question_localisation_explanation_no_html",
                        "ck_question_localisation_tags_no_html");
    }
}
