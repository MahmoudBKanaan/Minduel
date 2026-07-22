package com.minduel.profile.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ParticipantProfileMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V032__create_participant_profile.sql");

    @Test
    void migrationDefinesPseudonymousBilingualVersionedProfile() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "account_id uuid primary key",
                        "alias varchar(120)",
                        "alias_canonical varchar(120)",
                        "avatar_id uuid",
                        "bio varchar(1200) null",
                        "country_band varchar(40) null",
                        "education_band varchar(40) null",
                        "language char(2)",
                        "version bigint",
                        "created_at timestamptz",
                        "updated_at timestamptz",
                        "language in ('en', 'ar')");
    }

    @Test
    void activeCanonicalAliasIsUniqueAndGraphemeRulesRemainApplicationOwned() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "unique index uq_participant_profile_active_alias_canonical",
                        "grapheme-count and content rules are enforced in the application layer");
    }
}
