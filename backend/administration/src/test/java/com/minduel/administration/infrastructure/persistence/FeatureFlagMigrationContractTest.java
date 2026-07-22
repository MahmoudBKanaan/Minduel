package com.minduel.administration.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class FeatureFlagMigrationContractTest {
    @Test
    void definesEnvironmentScopedFlagsWithUniqueKeyAndAudit() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V131__create_feature_flag.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.feature_flag",
                        "unique (key, environment)",
                        "uq_feature_flag_key_environment",
                        "value_json jsonb not null",
                        "create table minduel.feature_flag_audit",
                        "audit_feature_flag_change",
                        "trg_feature_flag_audit",
                        "idx_feature_flag_environment_enabled")
                .doesNotContain("payload_ciphertext");
    }
}
