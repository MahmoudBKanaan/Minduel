package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ReportMigrationContractTest {
    @Test
    void definesEncryptedSeparatedIndexedReports() throws Exception {
        String sql = Files.readString(Path.of("src", "main", "resources", "db", "migration", "V091__create_report.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.report",
                        "note_ciphertext bytea null",
                        "reporter_account_id <> target_account_id",
                        "idx_report_status_severity_created",
                        "idx_report_target_created",
                        "idx_report_battle")
                .doesNotContain("note_plaintext");
    }
}
