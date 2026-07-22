package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CompetitionVectorMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V054__create_competition_vector.sql");

    @Test
    void migrationDefinesExactly32DimensionsAndActivationImmutability() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.competition_vector",
                        "competition_version_id uuid primary key",
                        "values vector(32) not null",
                        "algorithm_version varchar(40) not null",
                        "references minduel.competition_version (id) on delete restrict",
                        "check (vector_dims(values) = 32)",
                        "protect_active_competition_vector",
                        "governed_lifecycle = 'active'",
                        "before insert or update or delete",
                        "trg_competition_vector_immutable_after_activation");
    }
}
