package com.minduel.administration.application.operations;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ReleaseEvidenceMigrationContractTest {
    @Test
    void migrationCreatesVersionedAppendOnlyReleaseEvidence() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V161__create_release_evidence.sql"));
        assertThat(sql)
                .contains("CREATE TABLE minduel.release_evidence")
                .contains("UNIQUE (release_key, evidence_type, evidence_version)")
                .contains("CREATE TRIGGER trg_release_evidence_reject_update")
                .contains("release_evidence is append-only");
    }
}
