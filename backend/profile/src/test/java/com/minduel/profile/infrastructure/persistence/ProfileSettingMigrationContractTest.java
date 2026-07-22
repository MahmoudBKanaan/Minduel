package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ProfileSettingMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V033__create_profile_setting.sql");

    @Test
    void migrationDefinesIndependentPerFieldControlsAndUniqueness() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "id uuid primary key",
                        "account_id uuid not null",
                        "field_name varchar(60) not null",
                        "visible boolean not null",
                        "matching_enabled boolean not null",
                        "updated_at timestamptz not null",
                        "unique (account_id, field_name)",
                        "visibility and matching permission are independent controls");
    }
}
