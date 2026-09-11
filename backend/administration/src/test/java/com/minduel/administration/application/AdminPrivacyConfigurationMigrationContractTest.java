package com.minduel.administration.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AdminPrivacyConfigurationMigrationContractTest {
    @Test
    void migrationAddsVersionedPrivacyWorkflowAndAppendOnlyConfigurationEvidence() throws Exception {
        String sql = Files.readString(Path.of(
                "src/main/resources/db/migration/V160__complete_admin_privacy_and_configuration_workflows.sql"));
        assertThat(sql)
                .contains(
                        "identity_verification_status",
                        "CREATE TABLE minduel.privacy_request_exception",
                        "ADD COLUMN version bigint NOT NULL DEFAULT 0",
                        "CREATE TABLE minduel.runtime_configuration_audit",
                        "CREATE TRIGGER trg_runtime_configuration_audit");
    }
}
