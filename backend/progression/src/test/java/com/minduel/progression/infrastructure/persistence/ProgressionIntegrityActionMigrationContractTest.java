package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ProgressionIntegrityActionMigrationContractTest {
    @Test
    void definesDualApprovedImmutableCorrections() throws Exception {
        String sql = Files.readString(Path.of(
                        "src", "main", "resources", "db", "migration", "V083__create_progression_integrity_action.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.progression_integrity_action",
                        "action <> 'correction'",
                        "approved_by is not null and requested_by <> approved_by",
                        "trg_progression_integrity_action_immutable",
                        "before update or delete",
                        "idx_progression_integrity_action_award_created");
    }
}
