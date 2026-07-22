package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class BattleStateEventMigrationContractTest {
    @Test
    void definesAppendOnlyRedactedSequencedEvents() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V077__create_battle_state_event.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.battle_state_event",
                        "unique (battle_id, sequence)",
                        "battle_event_payload_is_redacted",
                        "trg_battle_state_event_immutable",
                        "before update or delete",
                        "idx_battle_state_event_battle_occurred",
                        "idx_battle_state_event_correlation");
    }
}
