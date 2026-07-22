package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ConsentRecordMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V023__create_consent_record.sql");

    @Test
    void migrationDefinesDecisionEvidenceAndPrimaryIndexContracts() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "account_id uuid not null",
                        "consent_type varchar(40)",
                        "policy_document_id uuid null",
                        "decision varchar(20)",
                        "language char(2)",
                        "recorded_at timestamptz",
                        "source varchar(30)",
                        "evidence_json jsonb",
                        "decision in ('accept', 'withdraw')",
                        "on minduel.consent_record (account_id, consent_type, recorded_at desc)");
    }

    @Test
    void databaseRejectsUpdatesAndDeletesRatherThanRelyingOnApplicationConvention() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "function minduel.reject_immutable_mutation()",
                        "consent_record_reject_update",
                        "before update on minduel.consent_record",
                        "consent_record_reject_delete",
                        "before delete on minduel.consent_record");
        assertThat(sql).doesNotContain("set_updated_at");
    }
}
