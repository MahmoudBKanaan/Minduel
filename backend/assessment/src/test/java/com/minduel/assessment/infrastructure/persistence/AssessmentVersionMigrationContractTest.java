package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AssessmentVersionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V042__create_assessment_version.sql");

    @Test
    void migrationDefinesGovernedOneHundredItemProductionVersions() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.assessment_version",
                        "semantic_version varchar(30) not null",
                        "expected_items int not null",
                        "algorithm_version varchar(40) not null",
                        "content_hash char(64) not null",
                        "approved_by uuid null",
                        "published_at timestamptz null",
                        "unique (semantic_version)",
                        "lifecycle <> 'active' or expected_items = 100",
                        "idx_assessment_version_lifecycle",
                        "does not constitute diagnosis");
        assertThat(sql).contains("in_review", "suspended");
    }
}
