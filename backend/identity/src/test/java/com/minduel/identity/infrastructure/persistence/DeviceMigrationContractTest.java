package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class DeviceMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V013__create_device.sql");

    @Test
    void migrationDefinesRequiredColumnsOwnershipAndIndexes() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.device",
                        "display_name varchar(100)",
                        "platform varchar(20)",
                        "app_version varchar(40)",
                        "risk_state varchar(32)",
                        "created_at timestamptz",
                        "last_seen_at timestamptz",
                        "revoked_at timestamptz null",
                        "foreign key (account_id) references minduel.account (id)",
                        "unique (id, account_id)",
                        "on minduel.device (account_id, last_seen_at desc)");
    }
}
