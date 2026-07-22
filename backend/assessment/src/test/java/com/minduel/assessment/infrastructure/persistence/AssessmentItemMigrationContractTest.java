package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AssessmentItemMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V043__create_assessment_item.sql");

    @Test
    void migrationDefinesVersionScopedHundredItemCatalogueConstraints() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.assessment_item",
                        "assessment_version_id uuid not null",
                        "stable_key varchar(80) not null",
                        "ordinal int not null",
                        "reverse_key boolean not null",
                        "item_quality numeric(6,5) not null",
                        "unique (assessment_version_id, stable_key)",
                        "unique (assessment_version_id, ordinal)",
                        "check (ordinal between 1 and 100)",
                        "check (item_quality between 0 and 1)");
    }
}
