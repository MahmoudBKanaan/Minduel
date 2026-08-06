package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Applies the post-Flyway synthetic seed twice and proves its complete stable inventory. */
@Tag("database-integration")
@Testcontainers
class LocalSeedTest {
    private static final String MIGRATOR_PASSWORD = "test-only-migrator-password";
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_local_seed")
            .withUsername("postgres")
            .withPassword("test-only");

    @Test
    void appliesTwiceWithPoliciesAvatarsAliasReferencesAndCompleteBilingualAssessment() throws Exception {
        DatabaseMigrationSupport.applyInfrastructurePrerequisites(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            statement.execute("ALTER ROLE minduel_migrator LOGIN PASSWORD '" + MIGRATOR_PASSWORD + "'");
        }
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), "minduel_migrator", MIGRATOR_PASSWORD)
                .locations(DatabaseMigrationSupport.flywayLocations())
                .validateOnMigrate(true)
                .outOfOrder(false)
                .cleanDisabled(true)
                .load();
        flyway.migrate();

        String roles = Files.readString(
                DatabaseMigrationSupport.repositoryRoot().resolve("infrastructure/postgres/roles.sql"));
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            statement.execute(roles);
        }

        String seed = Files.readString(DatabaseMigrationSupport.repositoryRoot()
                .resolve("infrastructure/postgres/seed/001_synthetic_local_seed.sql"));
        try (Connection connection =
                        DriverManager.getConnection(postgres.getJdbcUrl(), "minduel_migrator", MIGRATOR_PASSWORD);
                Statement statement = connection.createStatement()) {
            statement.execute(seed);
            statement.execute(seed);

            assertThat(count(statement, "SELECT count(*) FROM minduel.policy_document WHERE version='local-1.0.0'"))
                    .isEqualTo(7);
            assertThat(count(statement, """
                    SELECT count(*) FROM minduel.policy_localisation localisation
                    JOIN minduel.policy_document document ON document.id=localisation.policy_document_id
                    WHERE document.version='local-1.0.0'
                    """)).isEqualTo(14);
            assertThat(count(
                            statement,
                            "SELECT count(*) FROM minduel.avatar WHERE licence_ref='bundled-minduel-local-review'"))
                    .isEqualTo(6);
            assertThat(count(statement, "SELECT count(*) FROM minduel.local_alias_validation_reference"))
                    .isEqualTo(15);
            assertThat(count(statement, """
                    SELECT count(*) FROM minduel.assessment_version
                    WHERE semantic_version LIKE 'local-acp1-%' AND lifecycle='ACTIVE'
                    """)).isEqualTo(2);
            assertThat(count(statement, """
                    SELECT count(*) FROM minduel.assessment_item item
                    JOIN minduel.assessment_version version ON version.id=item.assessment_version_id
                    WHERE version.semantic_version LIKE 'local-acp1-%'
                    """)).isEqualTo(200);
            assertThat(count(statement, """
                    SELECT count(*) FROM minduel.assessment_item_localisation localisation
                    JOIN minduel.assessment_item item ON item.id=localisation.assessment_item_id
                    JOIN minduel.assessment_version version ON version.id=item.assessment_version_id
                    WHERE version.semantic_version LIKE 'local-acp1-%'
                      AND localisation.language=version.language
                    """)).isEqualTo(200);
            assertThat(count(statement, """
                    SELECT count(*) FROM minduel.item_weight weight
                    JOIN minduel.assessment_item item ON item.id=weight.assessment_item_id
                    JOIN minduel.assessment_version version ON version.id=item.assessment_version_id
                    WHERE version.semantic_version LIKE 'local-acp1-%'
                    """)).isEqualTo(6400);
            assertThat(count(statement, """
                    SELECT count(*) FROM minduel.consistency_pair pair
                    JOIN minduel.assessment_version version ON version.id=pair.assessment_version_id
                    WHERE version.semantic_version LIKE 'local-acp1-%'
                    """)).isEqualTo(20);
        }
    }

    private static long count(Statement statement, String query) throws Exception {
        try (ResultSet result = statement.executeQuery(query)) {
            result.next();
            return result.getLong(1);
        }
    }
}
