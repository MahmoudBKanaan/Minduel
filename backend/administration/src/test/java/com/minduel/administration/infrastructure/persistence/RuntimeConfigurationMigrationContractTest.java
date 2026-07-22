package com.minduel.administration.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class RuntimeConfigurationMigrationContractTest {
    @Test
    void definesTypedRuntimeConfigurationWithUniqueKeyAndEnvironment() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V132__create_runtime_configuration.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.runtime_configuration",
                        "schema_version int not null",
                        "value_json jsonb not null",
                        "unique (key, environment)",
                        "uq_runtime_configuration_key_environment",
                        "ck_runtime_configuration_value_typed",
                        "value_json ? 'type'",
                        "value_json ? 'value'",
                        "ck_runtime_configuration_schema_version check (schema_version >= 1)",
                        "idx_runtime_configuration_environment_key")
                .doesNotContain("payload_ciphertext");
    }
}
