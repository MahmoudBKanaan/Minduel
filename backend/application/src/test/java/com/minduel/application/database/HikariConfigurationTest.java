package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class HikariConfigurationTest {
    private static final Path RESOURCES = Path.of("src", "main", "resources");

    @Test
    void everyEnvironmentPinsPoolSizeAndThirtySecondConnectionTimeout() throws IOException {
        for (String profile : List.of("local", "test", "staging", "production")) {
            String yaml = Files.readString(RESOURCES.resolve("application-" + profile + ".yaml"));
            assertThat(yaml).contains("maximum-pool-size:", "connection-timeout: 30000");
        }
    }

    @Test
    void leakDetectionIsNonProductionOnlyAndProductionPinsDatabaseTimeouts() throws IOException {
        for (String profile : List.of("local", "test", "staging")) {
            assertThat(Files.readString(RESOURCES.resolve("application-" + profile + ".yaml")))
                    .contains("leak-detection-threshold:");
        }

        String production = Files.readString(RESOURCES.resolve("application-production.yaml"));
        assertThat(production).doesNotContain("leak-detection-threshold");
        assertThat(production).contains("statement_timeout", "lock_timeout");
    }
}
