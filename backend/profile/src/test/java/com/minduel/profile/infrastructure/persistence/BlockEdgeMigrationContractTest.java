package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class BlockEdgeMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V036__create_block_edge.sql");

    @Test
    void migrationDefinesDirectionalLifecycleAndBidirectionalIndexes() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.block_edge",
                        "blocker_account_id uuid not null",
                        "blocked_account_id uuid not null",
                        "context_type varchar(20) not null",
                        "context_id uuid null",
                        "created_at timestamptz not null",
                        "removed_at timestamptz null",
                        "check (blocker_account_id <> blocked_account_id)",
                        "uq_block_edge_active_pair",
                        "idx_block_edge_active_blocker",
                        "idx_block_edge_active_blocked",
                        "where removed_at is null");
    }
}
