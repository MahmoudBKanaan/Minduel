package com.minduel.matchmaking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

final class AffinityHnswIndexMigrationContractTest {
    private static final Path MIGRATION = Path.of(
            "src", "main", "resources", "db", "migration", "V062__affinity_hnsw_index.sql");

    @Test
    void migrationBuildsHnswCosineIndexOnCurrentMatchingVectorsWithMaintenanceNotes()
            throws IOException {
        String sql = Files.readString(MIGRATION);
        String lower = sql.toLowerCase(Locale.ROOT);

        assertThat(lower).contains("using hnsw");
        assertThat(lower).contains("vector_cosine_ops");
        assertThat(lower).contains("minduel.affinity_vector");
        assertThat(lower).contains("idx_affinity_vector_current_hnsw_cosine");
        assertThat(lower).contains("superseded_at is null");
        assertThat(lower).contains("matching_enabled = true");
        assertThat(lower).contains("ef_construction");
        // Maintenance documentation (ops runbook embedded in migration / comment).
        assertThat(lower).contains("reindex");
        assertThat(lower).contains("concurrently");
        assertThat(lower).contains("analyze");
        assertThat(lower).contains("comment on index");
        assertThat(lower).contains("exact pair");
        assertThat(lower).contains("hard filter");
    }
}
