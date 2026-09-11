package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ParticipantProgressionMigrationContractTest {
    @Test
    void definesBoundedVersionedProgression() throws Exception {
        String sql = Files.readString(Path.of(
                        "src", "main", "resources", "db", "migration", "V081__create_participant_progression.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.participant_progression",
                        "account_id uuid primary key",
                        "total_experience between 0 and 1000",
                        "title_index between 0 and 9",
                        "version >= 0",
                        "participant_progression_set_updated_at",
                        "idx_participant_progression_title_experience");
    }
}
