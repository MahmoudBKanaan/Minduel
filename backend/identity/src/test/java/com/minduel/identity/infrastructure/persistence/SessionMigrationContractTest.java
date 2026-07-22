package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class SessionMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V014__create_session.sql");

    @Test
    void migrationDefinesHashedTokensOwnershipAndPrimaryIndexes() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.session",
                        "foreign key (account_id) references minduel.account (id)",
                        "foreign key (device_id) references minduel.device (id)",
                        "foreign key (device_id, account_id) references minduel.device (id, account_id)",
                        "unique (token_family_id, refresh_token_hash)",
                        "on minduel.session (account_id, expires_at)",
                        "on minduel.session (device_id)");
        assertThat(sql).contains("refresh_token_hash bytea", "previous_hash bytea");
        assertThat(sql).doesNotContain("refresh_token varchar", "refresh_token text");
    }
}
