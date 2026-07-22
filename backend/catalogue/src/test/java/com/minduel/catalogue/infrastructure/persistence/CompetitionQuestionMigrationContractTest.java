package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CompetitionQuestionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V059__create_competition_question.sql");

    @Test
    void migrationDefinesWeightedCompetitionQuestionAssociation() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.competition_question",
                        "competition_version_id uuid not null",
                        "question_version_id uuid not null",
                        "weight numeric(6,5) not null",
                        "primary key (competition_version_id, question_version_id)",
                        "references minduel.competition_version (id) on delete restrict",
                        "references minduel.question_version (id) on delete restrict",
                        "weight between 0 and 1",
                        "idx_competition_question_question_version");
    }
}
