package com.minduel.battle.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class BattleParticipantMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V072__create_battle_participant.sql");

    @Test
    void migrationDefinesUniqueBattleSeatsAndAccounts() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.battle_participant",
                        "battle_id uuid not null",
                        "account_id uuid not null",
                        "seat char(1) not null",
                        "public_alias_snapshot varchar(120) not null",
                        "avatar_snapshot uuid not null",
                        "unique (battle_id, seat)",
                        "unique (battle_id, account_id)",
                        "seat in ('a', 'b')",
                        "idx_battle_participant_account_battle");
    }
}
