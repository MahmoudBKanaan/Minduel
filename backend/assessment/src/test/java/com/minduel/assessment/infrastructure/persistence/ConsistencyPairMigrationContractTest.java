package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ConsistencyPairMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V046__create_consistency_pair.sql");

    @Test
    void migrationDefinesVersionOwnedWeightedConsistencyPairs() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.consistency_pair",
                        "assessment_version_id uuid not null",
                        "first_item_id uuid not null",
                        "second_item_id uuid not null",
                        "relation varchar(20) not null",
                        "weight numeric(6,5) not null",
                        "unique (assessment_version_id, first_item_id, second_item_id)",
                        "check (first_item_id <> second_item_id)",
                        "relation in ('same', 'opposed')",
                        "check (weight between 0 and 1)",
                        "consistency_pair_validate_version");
    }
}
