package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AvatarMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V031__create_avatar.sql");

    @Test
    void migrationDefinesVersionedLicensedBilingualAvatarAssets() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "id uuid primary key",
                        "version integer not null",
                        "asset_key varchar(255)",
                        "alt_en varchar(200)",
                        "alt_ar varchar(200)",
                        "lifecycle varchar(20)",
                        "licence_ref varchar(255)",
                        "content_hash char(64)",
                        "unique (id, version)");
    }

    @Test
    void databaseProtectsActiveAssetKeyAndHashFromMutation() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "function minduel.reject_active_avatar_asset_mutation()",
                        "old.lifecycle in ('active', 'retired')",
                        "new.asset_key is distinct from old.asset_key",
                        "new.content_hash is distinct from old.content_hash",
                        "avatar_protect_active_asset");
    }
}
