package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class DatabaseFoundationMigrationTest {
    private static final Path MIGRATIONS = Path.of("src", "main", "resources", "db", "migration");
    private static final Path FOUNDATION = MIGRATIONS.resolve("V001__extensions.sql");

    @Test
    void foundationEnablesOnlyApprovedExtensionsAndUtcSchemaDefaults() throws IOException {
        String sql = Files.readString(FOUNDATION).toLowerCase(Locale.ROOT);

        assertThat(sql).contains("create extension if not exists vector");
        assertThat(sql).contains("create extension if not exists pgcrypto");
        assertThat(sql).contains("create schema if not exists minduel");
        assertThat(sql).contains("alter database %i set timezone to %l");
        assertThat(sql).contains("set timezone to 'utc'");
    }

    @Test
    void migrationsProhibitPostgresEnumTypesAndDocumentCheckConstraints() throws IOException {
        Pattern postgresEnum =
                Pattern.compile("create\\s+type\\s+.+?\\s+as\\s+enum", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        String allMigrations = readAllMigrations();

        assertThat(postgresEnum.matcher(allMigrations).find()).isFalse();
        assertThat(allMigrations.toLowerCase(Locale.ROOT)).contains("check (status in");
    }

    @Test
    void updatedAtFunctionIsReusableAndImmutableFamiliesAreExcluded() throws IOException {
        String sql = Files.readString(FOUNDATION).toLowerCase(Locale.ROOT);
        String executableSql = sql.replaceAll("(?m)--.*$", "");

        assertThat(sql).contains("function minduel.set_updated_at()", "new.updated_at := current_timestamp");
        assertThat(sql).contains("mutable rows only");
        assertThat(sql).contains("audit", "consent", "score", "fairness", "result");
        assertThat(executableSql).doesNotContain("create trigger");
    }

    private static String readAllMigrations() throws IOException {
        StringBuilder migrations = new StringBuilder();
        try (var paths = Files.list(MIGRATIONS)) {
            for (Path path : paths.filter(candidate -> candidate.toString().endsWith(".sql"))
                    .toList()) {
                migrations.append(Files.readString(path)).append('\n');
            }
        }
        return migrations.toString();
    }
}
