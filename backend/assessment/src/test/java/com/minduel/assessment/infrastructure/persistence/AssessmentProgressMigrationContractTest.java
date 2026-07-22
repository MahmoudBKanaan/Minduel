package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AssessmentProgressMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V047__create_assessment_progress.sql");

    @Test
    void migrationDefinesOwnerVersionStateAndRevisionControls() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.assessment_progress",
                        "account_id uuid not null",
                        "assessment_version_id uuid not null",
                        "last_ordinal int not null",
                        "client_revision bigint not null",
                        "server_revision bigint not null",
                        "status in ('in_progress', 'completed', 'invalidated')",
                        "uq_assessment_progress_active_account_version",
                        "where status = 'in_progress'",
                        "server-revision optimistic concurrency");
    }
}
