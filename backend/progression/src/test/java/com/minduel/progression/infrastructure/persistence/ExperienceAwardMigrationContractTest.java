package com.minduel.progression.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ExperienceAwardMigrationContractTest {
    @Test
    void definesIdempotentBoundedVersionedAwards() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V082__create_experience_award.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.experience_award",
                        "unique (battle_id, account_id)",
                        "amount between 0 and 1",
                        "status in ('pending', 'applied', 'held', 'reversed')",
                        "new_total = previous_total + amount",
                        "idx_experience_award_account_created",
                        "idx_experience_award_status_created");
    }
}
