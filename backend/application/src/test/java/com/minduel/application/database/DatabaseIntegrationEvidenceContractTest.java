package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Documents the intended database-integration verification command and evidence layout without
 * executing the heavy suite here.
 */
class DatabaseIntegrationEvidenceContractTest {
    @Test
    void documentsMavenCommandAndEvidencePaths() throws Exception {
        Path readme = Path.of("src/test/resources/db/database-integration-README.md");
        assertThat(Files.exists(readme)).isTrue();
        String text = Files.readString(readme);
        assertThat(text)
                .contains(
                        "./mvnw -pl application -am verify -Pdatabase-integration",
                        "target/database-integration-evidence",
                        "all-migrations-flyway.txt",
                        "privilege-matrix.csv");
    }
}
