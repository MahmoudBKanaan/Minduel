package com.minduel.audit.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AuditEventMigrationContractTest {
    @Test
    void definesAppendOnlyRestrictedMonthlyPartitionedAuditEvents() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V121__create_audit_event.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.audit_event",
                        "partition by range (occurred_at)",
                        "audit_event_y2026m07",
                        "audit_event_default",
                        "metadata jsonb not null",
                        "append-only",
                        "trg_audit_event_reject_update",
                        "trg_audit_event_reject_delete",
                        "minduel_audit_reader",
                        "idx_audit_event_correlation")
                .doesNotContain("on update cascade")
                .doesNotContain("payload_ciphertext");
    }
}
