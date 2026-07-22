package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ContentBoundaryMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V034__create_content_boundary.sql");

    @Test
    void migrationDefinesOwnedUniqueContentBoundaryPreferences() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.content_boundary",
                        "id uuid primary key",
                        "account_id uuid not null",
                        "boundary_code varchar(60) not null",
                        "excluded boolean not null",
                        "updated_at timestamptz not null",
                        "foreign key (account_id) references minduel.account (id)",
                        "unique (account_id, boundary_code)",
                        "check (length(btrim(boundary_code)) > 0)",
                        "execute function minduel.set_updated_at()");
    }
}
