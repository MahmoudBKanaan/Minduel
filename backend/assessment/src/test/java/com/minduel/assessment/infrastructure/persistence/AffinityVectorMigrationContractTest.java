package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AffinityVectorMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V049__create_affinity_vector.sql");

    @Test
    void migrationDefinesCurrentThirtyTwoDimensionalRestrictedVector() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.affinity_vector",
                        "values vector(32) not null",
                        "confidence_values numeric(8,6)[] not null",
                        "quality_flags jsonb not null",
                        "vector_between(values, -1, 1)",
                        "cardinality(confidence_values) = 32",
                        "numeric_array_between(confidence_values, 0, 1)",
                        "create unique index uq_affinity_vector_current_account",
                        "where superseded_at is null",
                        "never a diagnosis");
    }
}
