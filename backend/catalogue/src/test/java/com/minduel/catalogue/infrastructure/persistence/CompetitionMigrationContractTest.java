package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CompetitionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V051__create_competition.sql");

    @Test
    void migrationDefinesStableRetirableCompetitionIdentity() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.competition",
                        "id uuid primary key",
                        "stable_key varchar(100) not null",
                        "created_at timestamptz not null",
                        "retired_at timestamptz null",
                        "unique (stable_key)",
                        "idx_competition_active_created");
    }
}
