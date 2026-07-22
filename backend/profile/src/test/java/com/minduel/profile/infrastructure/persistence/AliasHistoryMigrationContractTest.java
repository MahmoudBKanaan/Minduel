package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AliasHistoryMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V035__create_alias_history.sql");

    @Test
    void migrationDefinesEncryptedRestrictedRetentionHistory() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.alias_history",
                        "id uuid primary key",
                        "account_id uuid not null",
                        "alias_ciphertext bytea not null",
                        "alias_lookup_hash bytea not null",
                        "changed_at timestamptz not null",
                        "reason varchar(40) not null",
                        "foreign key (account_id) references minduel.account (id)",
                        "idx_alias_history_account_changed",
                        "restricted-retention encrypted alias history");
        assertThat(sql).doesNotContain("alias_plaintext");
    }
}
