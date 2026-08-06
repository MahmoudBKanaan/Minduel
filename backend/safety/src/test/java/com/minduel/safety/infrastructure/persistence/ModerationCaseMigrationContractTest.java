package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ModerationCaseMigrationContractTest {
    @Test
    void definesVersionedConstrainedWorkflow() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V092__create_moderation_case.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.moderation_case",
                        "version bigint not null default 0",
                        "version >= 0",
                        "enforce_moderation_case_workflow",
                        "trg_moderation_case_workflow",
                        "before update of state",
                        "idx_moderation_case_state_priority_due",
                        "idx_moderation_case_assignee_state");
    }
}
