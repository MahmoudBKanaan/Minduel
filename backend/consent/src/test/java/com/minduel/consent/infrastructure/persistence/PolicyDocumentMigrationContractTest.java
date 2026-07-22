package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PolicyDocumentMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V021__create_policy_document.sql");

    @Test
    void migrationDefinesVersioningMakerCheckerAndHashControls() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.policy_document",
                        "policy_type varchar(40)",
                        "version varchar(40)",
                        "lifecycle varchar(20)",
                        "content_hash char(64)",
                        "unique (policy_type, version)",
                        "created_by <> approved_by",
                        "content_hash ~ '^[0-9a-f]{64}$'");
    }
}
