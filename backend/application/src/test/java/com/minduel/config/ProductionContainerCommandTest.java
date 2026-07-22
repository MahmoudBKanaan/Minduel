package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ProductionContainerCommandTest {
    @Test
    void startupCommandIsContainerAwareBoundedUtcAndDisablesHeapDumps() throws IOException {
        String dockerfile = Files.readString(Path.of("Dockerfile"));
        for (String required : new String[] {
            "-XX:+UseContainerSupport",
            "-XX:InitialRAMPercentage=25.0",
            "-XX:MaxRAMPercentage=75.0",
            "-XX:-HeapDumpOnOutOfMemoryError",
            "-XX:+ExitOnOutOfMemoryError",
            "-Duser.timezone=UTC"
        }) {
            assertTrue(dockerfile.contains(required));
        }
        String yaml = Files.readString(Path.of("src/main/resources/application.yaml"));
        assertTrue(yaml.contains("shutdown: graceful"));
        assertTrue(yaml.contains("timeout-per-shutdown-phase: 60s"));
    }
}
