package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class BattleMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V071__create_battle.sql");

    @Test
    void migrationDefinesAuthoritativeVersionedBattleAggregate() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.battle",
                        "match_reservation_id uuid not null",
                        "competition_version_id uuid null",
                        "current_round int not null",
                        "sequence bigint not null",
                        "version bigint not null",
                        "unique (match_reservation_id)",
                        "references minduel.match_reservation (id) on delete restrict",
                        "references minduel.competition_version (id) on delete restrict",
                        "current_round between 0 and 10",
                        "sequence >= 0",
                        "protect_final_battle_rule_versions",
                        "old.state in ('completed', 'cancelled') or new.state in ('completed', 'cancelled')",
                        "trg_battle_final_rule_versions_immutable",
                        "idx_battle_state_created");
    }
}
