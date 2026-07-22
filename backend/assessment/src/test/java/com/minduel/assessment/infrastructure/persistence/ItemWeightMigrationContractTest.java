package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ItemWeightMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V045__create_item_weight.sql");

    @Test
    void migrationDefinesSignedCompositeWeightsAndPublicationGate() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.item_weight",
                        "assessment_item_id uuid not null",
                        "dimension_id smallint not null",
                        "weight numeric(8,6) not null",
                        "primary key (assessment_item_id, dimension_id)",
                        "check (weight between -1 and 1)",
                        "having count(item_weight.dimension_id) <> 32",
                        "assessment_version_validate_item_weights",
                        "item_weight_protect_published");
    }
}
