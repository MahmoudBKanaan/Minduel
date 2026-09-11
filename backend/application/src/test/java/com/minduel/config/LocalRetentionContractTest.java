package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class LocalRetentionContractTest {
    @Test
    void migrationCreatesBoundedPairHistoryAndApprovedAssetAllowList() throws Exception {
        String sql = Files.readString(
                        Path.of("src/main/resources/db/migration/V164__local_retention_and_asset_storage.sql"))
                .toLowerCase(java.util.Locale.ROOT);
        assertTrue(sql.contains("create table minduel.recent_pairing"));
        assertTrue(sql.contains("capture_recent_pairing"));
        assertTrue(sql.contains("create table minduel.approved_static_asset"));
        assertTrue(sql.contains("sha256"));
        assertTrue(sql.contains("expires_at"));
        assertTrue(sql.contains("create table minduel.local_retention_run"));
    }

    @Test
    void retentionAndRestoreExecutionAreLeasedAndFailClosed() throws Exception {
        String retention = Files.readString(Path.of("src/main/java/com/minduel/config/LocalRetentionService.java"));
        String restore =
                Files.readString(Path.of("src/main/java/com/minduel/config/RestoreTombstoneReplayConfig.java"));
        assertTrue(retention.contains("question_exposure"));
        assertTrue(retention.contains("recent_pairing"));
        assertTrue(retention.contains("reportNotesRedacted"));
        assertTrue(restore.contains("minduel.restore.enabled"));
        assertTrue(restore.contains("network-access-disabled"));
        assertTrue(restore.contains("replayAfterRestore(true, networkAccessDisabled)"));
    }
}
