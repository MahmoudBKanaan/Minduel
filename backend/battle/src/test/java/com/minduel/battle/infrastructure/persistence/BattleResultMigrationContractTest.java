package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class BattleResultMigrationContractTest {
    @Test
    void definesBoundedImmutableFinalResults() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V078__create_battle_result.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.battle_result",
                        "unique (battle_id)",
                        "account_a_raw between 0 and 100",
                        "account_b_raw between 0 and 100",
                        "account_a_strikes between 0 and 10",
                        "account_b_strikes between 0 and 10",
                        "account_a_penalty in (0, 10)",
                        "account_b_penalty in (0, 10)",
                        "account_a_adjusted between 0 and 100",
                        "account_b_adjusted between 0 and 100",
                        "trg_battle_result_immutable",
                        "before update or delete");
    }
}
