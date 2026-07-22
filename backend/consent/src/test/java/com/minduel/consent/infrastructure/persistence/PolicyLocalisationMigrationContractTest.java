package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PolicyLocalisationMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V022__create_policy_localisation.sql");

    @Test
    void migrationDefinesBilingualUniquenessAndBodyIntegrity() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "policy_document_id uuid",
                        "language char(2)",
                        "title varchar(200)",
                        "body text",
                        "body_hash char(64)",
                        "unique (policy_document_id, language)",
                        "language in ('en', 'ar')",
                        "body_hash ~ '^[0-9a-f]{64}$'");
    }
}
