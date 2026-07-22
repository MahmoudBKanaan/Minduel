package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AssessmentResponseMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V048__create_assessment_response.sql");

    @Test
    void migrationDefinesBinaryIdempotentProgressScopedResponses() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.assessment_response",
                        "progress_id uuid not null",
                        "item_id uuid not null",
                        "answer smallint not null",
                        "client_command_id uuid not null",
                        "answer in (-1, 1)",
                        "unique (progress_id, item_id)",
                        "unique (progress_id, client_command_id)",
                        "assessment_response_validate_scope");
    }
}
