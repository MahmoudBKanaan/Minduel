package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CompetitionVersionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V052__create_competition_version.sql");

    @Test
    void migrationDefinesBilingualGovernedCompetitionVersions() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.competition_version",
                        "competition_id uuid not null",
                        "version int not null",
                        "language char(2) not null",
                        "difficulty varchar(20) not null",
                        "duration_minutes int not null",
                        "safety_class varchar(30) not null",
                        "content_hash char(64) not null",
                        "unique (competition_id, version, language)",
                        "author_id <> approver_id",
                        "language in ('en', 'ar')");
    }
}
