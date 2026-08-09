package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class BackgroundJobContractTest {
    @Test
    void migrationAddsRetryClaimsWithoutSensitivePayloadColumns() throws Exception {
        Path migration = Path.of("src/main/resources/db/migration/V163__notification_dispatch_and_job_leases.sql");
        String sql = Files.readString(migration);
        assertTrue(sql.contains("next_attempt_at"));
        assertTrue(sql.contains("claimed_until"));
        assertTrue(sql.contains("last_error_code"));
        assertTrue(sql.contains("WHERE status = 'PENDING'"));
        assertTrue(!sql.toLowerCase(java.util.Locale.ROOT).contains("message_body"));
        assertTrue(!sql.toLowerCase(java.util.Locale.ROOT).contains("device_token"));
    }

    @Test
    void everyRequiredBackgroundJobUsesTheDistributedLease() throws Exception {
        String background =
                Files.readString(Path.of("src/main/java/com/minduel/config/BackgroundJobsRuntimeConfig.java"));
        String durable = Files.readString(Path.of("src/main/java/com/minduel/config/DurableLiveRuntimeConfig.java"));
        String outbox = Files.readString(Path.of("src/main/java/com/minduel/config/OutboxRuntimeConfig.java"));
        String notification =
                Files.readString(Path.of("src/main/java/com/minduel/config/LocalNotificationRuntimeConfig.java"));
        for (String job : new String[] {
            "presence-cleanup",
            "idempotency-cleanup",
            "privacy-export-generation",
            "privacy-deletion",
            "privacy-export-retention",
            "purpose-specific-retention",
            "approved-asset-retention",
            "media-room-reconciliation"
        }) {
            assertTrue(background.contains("leases.run(\"" + job + "\""), job);
        }
        assertTrue(durable.contains("leases.run(\"battle-timers\""));
        assertTrue(durable.contains("leases.run(\"match-reservation-expiry\""));
        assertTrue(outbox.contains("leases.run(\"outbox-dispatch\""));
        assertTrue(notification.contains("leases.run(\"notification-dispatch\""));
        assertTrue(notification.contains("CAST(? AS timestamptz) + INTERVAL '30 seconds'"));
    }
}
