package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PrivacyRequestMigrationContractTest {
    @Test
    void definesPrivacyRequestsWithActiveDeletionRateLimitAndTransitionAudit() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V111__create_privacy_request.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.privacy_request",
                        "type varchar(20) not null",
                        "status varchar(30) not null",
                        "retained_scope jsonb not null",
                        "uq_privacy_request_one_active_deletion",
                        "type = 'deletion'",
                        "idx_privacy_request_account_type_requested",
                        "create table minduel.privacy_request_transition_audit",
                        "audit_privacy_request_transition",
                        "trg_privacy_request_transition_audit")
                .doesNotContain("payload_ciphertext");
    }
}
