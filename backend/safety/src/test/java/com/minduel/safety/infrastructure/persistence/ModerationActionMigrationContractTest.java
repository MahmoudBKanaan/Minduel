package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ModerationActionMigrationContractTest {
    @Test
    void definesImmutableControlledModerationActions() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V093__create_moderation_action.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.moderation_action",
                        "action_type in ('information', 'warning', 'restriction', 'suspension', 'permanent_ban')",
                        "ends_at is null or ends_at >= starts_at",
                        "trg_moderation_action_immutable",
                        "before update or delete",
                        "idx_moderation_action_case_created",
                        "idx_moderation_action_target_starts");
    }
}
