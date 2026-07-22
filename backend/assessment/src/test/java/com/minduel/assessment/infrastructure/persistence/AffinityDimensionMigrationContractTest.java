package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AffinityDimensionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V041__create_affinity_dimension.sql");

    @Test
    void migrationDefinesExactlyThePermittedDimensionIdentifierRange() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.affinity_dimension",
                        "id smallint primary key",
                        "stable_key varchar(80) not null",
                        "group_key varchar(40) not null",
                        "low_pole_key varchar(120) not null",
                        "high_pole_key varchar(120) not null",
                        "version int not null",
                        "check (id between 1 and 32)",
                        "unique (stable_key)",
                        "not a diagnostic model");
    }
}
