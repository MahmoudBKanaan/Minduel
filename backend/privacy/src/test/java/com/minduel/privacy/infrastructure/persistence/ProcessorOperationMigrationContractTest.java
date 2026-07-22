package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ProcessorOperationMigrationContractTest {
    @Test
    void definesUniqueProcessorOperationsWithoutSensitivePayload() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V113__create_processor_operation.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.processor_operation",
                        "privacy_request_id uuid not null",
                        "processor_key varchar(80) not null",
                        "operation varchar(30) not null",
                        "unique (privacy_request_id, processor_key, operation)",
                        "uq_processor_operation_request_processor_operation",
                        "idx_processor_operation_request_status",
                        "sensitive payload content")
                .doesNotContain("payload bytea")
                .doesNotContain("payload jsonb")
                .doesNotContain("token_ciphertext")
                .doesNotContain("body text");
    }
}
