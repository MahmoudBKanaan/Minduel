package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.TreeSet;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.flywaydb.core.api.output.ValidateResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Full migration suite: empty database migrate, upgrade path from a prior target version, Flyway
 * checksum validation, and comparison against the committed table snapshot.
 */
@Tag("database-integration")
@Testcontainers
class AllMigrationsTest {
    private static final String LATEST_SUPPORTED_PRIOR_SCHEMA = "151";
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_all_migrations")
            .withUsername("postgres")
            .withPassword("test-only");

    @Test
    void migratesEmptyDatabaseValidatesChecksumsAndMatchesCommittedTableSnapshot() throws Exception {
        Flyway flyway =
                DatabaseMigrationSupport.flyway(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        MigrateResult migrateResult = flyway.migrate();
        assertThat(migrateResult.success).isTrue();
        assertThat(migrateResult.migrationsExecuted).isGreaterThan(0);

        ValidateResult validateResult = flyway.validateWithResult();
        assertThat(validateResult.validationSuccessful)
                .as("Flyway checksum validation: %s", validateResult.getAllErrorMessages())
                .isTrue();

        TreeSet<String> liveTables = loadLiveBaseTables();
        TreeSet<String> expectedTables = loadExpectedTables();
        assertThat(liveTables).containsExactlyElementsOf(expectedTables);
        assertCriticalBattleAndProgressionConstraints();

        writeEvidence("all-migrations-tables.txt", String.join("\n", liveTables) + "\n");
        writeEvidence(
                "all-migrations-flyway.txt",
                "migrationsExecuted=" + migrateResult.migrationsExecuted + "\n"
                        + "targetSchemaVersion=" + migrateResult.targetSchemaVersion + "\n"
                        + "validationSuccessful=" + validateResult.validationSuccessful + "\n");
    }

    @Test
    void upgradesFromPreviousTaggedSchemaVersionToLatest() throws Exception {
        try (PostgreSQLContainer upgrade = new PostgreSQLContainer(POSTGRES_18)
                .withDatabaseName("minduel_upgrade_path")
                .withUsername("postgres")
                .withPassword("test-only")) {
            upgrade.start();
            DatabaseMigrationSupport.applyInfrastructurePrerequisites(
                    upgrade.getJdbcUrl(), upgrade.getUsername(), upgrade.getPassword());
            Flyway baseline = Flyway.configure()
                    .dataSource(upgrade.getJdbcUrl(), upgrade.getUsername(), upgrade.getPassword())
                    .locations(DatabaseMigrationSupport.flywayLocations())
                    .target(LATEST_SUPPORTED_PRIOR_SCHEMA)
                    .validateOnMigrate(true)
                    .outOfOrder(false)
                    .cleanDisabled(true)
                    .load();
            MigrateResult first = baseline.migrate();
            assertThat(first.success).isTrue();

            Flyway latest =
                    DatabaseMigrationSupport.flyway(upgrade.getJdbcUrl(), upgrade.getUsername(), upgrade.getPassword());
            MigrateResult second = latest.migrate();
            assertThat(second.success).isTrue();
            assertThat(second.migrationsExecuted).isGreaterThanOrEqualTo(1);

            ValidateResult validateResult = latest.validateWithResult();
            assertThat(validateResult.validationSuccessful).isTrue();

            writeEvidence(
                    "upgrade-from-151.txt",
                    "firstTarget=" + LATEST_SUPPORTED_PRIOR_SCHEMA + "\n"
                            + "firstExecuted=" + first.migrationsExecuted + "\n"
                            + "secondExecuted=" + second.migrationsExecuted + "\n"
                            + "finalVersion=" + second.targetSchemaVersion + "\n");
            upgrade.stop();
        }
    }

    private static TreeSet<String> loadLiveBaseTables() throws Exception {
        TreeSet<String> tables = new TreeSet<>();
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("""
                        SELECT table_name
                          FROM information_schema.tables
                         WHERE table_schema = 'minduel'
                           AND table_type = 'BASE TABLE'
                           AND table_name NOT LIKE 'audit_event_%'
                         ORDER BY table_name
                        """)) {
            while (result.next()) {
                tables.add(result.getString(1));
            }
        }
        return tables;
    }

    private static void assertCriticalBattleAndProgressionConstraints() throws Exception {
        TreeSet<String> constraints = new TreeSet<>();
        TreeSet<String> indexes = new TreeSet<>();
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("""
                        SELECT conname
                          FROM pg_constraint
                         WHERE connamespace = 'minduel'::regnamespace
                        """)) {
            while (result.next()) {
                constraints.add(result.getString(1));
            }
        }
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery("""
                        SELECT indexname
                          FROM pg_indexes
                         WHERE schemaname = 'minduel'
                        """)) {
            while (result.next()) {
                indexes.add(result.getString(1));
            }
        }
        assertThat(constraints)
                .contains(
                        "uq_peer_score_battle_round_scorer",
                        "uq_peer_score_client_command",
                        "ck_peer_score_range",
                        "uq_fairness_response_peer_score",
                        "ck_fairness_response_value",
                        "uq_battle_result_battle",
                        "ck_battle_result_raw_scores",
                        "ck_battle_result_adjusted_scores",
                        "ck_battle_result_adjustment",
                        "uq_experience_award_battle_account",
                        "ck_experience_award_amount",
                        "ck_experience_award_totals",
                        "ck_experience_award_total_change",
                        "ck_participant_progression_experience",
                        "ck_participant_progression_title");
        assertThat(indexes).contains("uq_fairness_response_client_command");
    }

    private static TreeSet<String> loadExpectedTables() throws Exception {
        Path expected = Path.of("src/test/resources/db/schema/expected-tables.txt");
        List<String> lines = Files.readAllLines(expected, StandardCharsets.UTF_8);
        TreeSet<String> tables = new TreeSet<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                tables.add(trimmed);
            }
        }
        return tables;
    }

    private static void writeEvidence(String fileName, String content) throws Exception {
        Path evidenceDir = Path.of("target", "database-integration-evidence");
        Files.createDirectories(evidenceDir);
        Files.writeString(evidenceDir.resolve(fileName), content, StandardCharsets.UTF_8);
    }
}
