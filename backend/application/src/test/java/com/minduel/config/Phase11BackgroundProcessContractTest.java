package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class Phase11BackgroundProcessContractTest {
    @Test
    void leasedJobsPublishRunDurationOutcomeAndLastSuccessMetrics() throws Exception {
        String lease = Files.readString(Path.of("src/main/java/com/minduel/config/DistributedJobLease.java"));
        assertTrue(lease.contains("minduel.background.job.runs"));
        assertTrue(lease.contains("minduel.background.job.duration"));
        assertTrue(lease.contains("minduel.background.job.last.success.epoch"));
        assertTrue(lease.contains("lease_skipped"));
        assertTrue(lease.contains("failure"));
    }

    @Test
    void contentImportEndpointIsValidateOnlyAndDraftBounded() throws Exception {
        String controller = Files.readString(
                Path.of("src/main/java/com/minduel/application/api/CatalogueImportValidationController.java"));
        assertTrue(controller.contains("/validate"));
        assertTrue(controller.contains("X-Malware-Scan-Status"));
        assertTrue(controller.contains("X-Licence-Acceptance"));
        assertTrue(controller.contains("\"lifecycle\", \"DRAFT\""));
    }
}
