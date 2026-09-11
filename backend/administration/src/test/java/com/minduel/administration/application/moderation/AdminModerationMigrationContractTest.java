package com.minduel.administration.application.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AdminModerationMigrationContractTest {
    @Test
    void migrationAddsEvidenceFindingsLinksAndAppealDecisionReason() throws Exception {
        String sql = Files.readString(Path.of(
                "../application/src/main/resources/db/migration/V159__admin_moderation_case_evidence_and_links.sql"));
        assertThat(sql)
                .contains("CREATE TABLE minduel.moderation_evidence_metadata")
                .contains("CREATE TABLE minduel.moderation_finding")
                .contains("CREATE TABLE minduel.moderation_case_link")
                .contains("ADD COLUMN decision_reason")
                .contains("REVOKE ALL");
    }
}
