package com.minduel.catalogue.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CompetitionLocalisationMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V053__create_competition_localisation.sql");

    @Test
    void migrationDefinesBoundedSearchableLocalisedContent() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.competition_localisation",
                        "competition_version_id uuid primary key",
                        "references minduel.competition_version (id) on delete restrict",
                        "title varchar(200) not null",
                        "description text not null",
                        "examples jsonb not null",
                        "warnings jsonb not null",
                        "char_length(btrim(title)) between 1 and 200",
                        "char_length(btrim(description)) between 1 and 5000",
                        "jsonb_string_array_with_limits(examples, 10, 500)",
                        "jsonb_string_array_with_limits(warnings, 20, 500)",
                        "search_document tsvector generated always as",
                        "using gin (search_document)");
    }
}
