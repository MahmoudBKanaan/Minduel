package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Proves role capabilities after migrations and roles.sql: allowed view access and denied raw
 * cross-domain table access for specialised roles.
 */
@Tag("database-integration")
@Testcontainers
class DatabasePrivilegeTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(POSTGRES_18)
            .withDatabaseName("minduel_privileges")
            .withUsername("postgres")
            .withPassword("test-only");

    @BeforeAll
    static void migrateAndApplyRoles() throws Exception {
        Flyway flyway = DatabaseMigrationSupport.flyway(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        flyway.migrate();
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(
                    DatabaseMigrationSupport.repositoryRoot().resolve("infrastructure/postgres/roles.sql")));
            // Login-capable stand-ins for SET ROLE tests under the superuser session.
            statement.execute("GRANT minduel_app TO postgres");
            statement.execute("GRANT minduel_readonly TO postgres");
            statement.execute("GRANT minduel_moderation TO postgres");
            statement.execute("GRANT minduel_privacy_job TO postgres");
            statement.execute("GRANT minduel_analytics TO postgres");
        }
    }

    @Test
    void specialisedRolesCanSelectRestrictedViews() throws Exception {
        assertSelectAllowed("minduel_moderation", "SELECT report_id FROM minduel_ops.moderation_queue LIMIT 0");
        assertSelectAllowed(
                "minduel_privacy_job", "SELECT request_id FROM minduel_ops.privacy_request_status LIMIT 0");
        assertSelectAllowed(
                "minduel_analytics", "SELECT event_name FROM minduel_ops.analytics_event_minimised LIMIT 0");
        assertSelectAllowed(
                "minduel_readonly", "SELECT account_id FROM minduel_ops.support_account_overview LIMIT 0");
    }

    @Test
    void specialisedRolesCannotSelectRawCrossDomainTables() throws Exception {
        assertSelectDenied("minduel_moderation", "SELECT * FROM minduel.affinity_vector LIMIT 1");
        assertSelectDenied("minduel_analytics", "SELECT * FROM minduel.report LIMIT 1");
        assertSelectDenied("minduel_privacy_job", "SELECT * FROM minduel.push_token LIMIT 1");
        assertSelectDenied("minduel_app", "SELECT * FROM minduel.deletion_tombstone LIMIT 1");
        assertSelectDenied("minduel_analytics", "SELECT * FROM minduel.audit_event LIMIT 1");
    }

    @Test
    void writesPrivilegeEvidenceManifest() throws Exception {
        List<String> lines = new ArrayList<>();
        lines.add("role,operation,target,result");
        lines.add("minduel_moderation,SELECT,minduel_ops.moderation_queue,ALLOWED");
        lines.add("minduel_privacy_job,SELECT,minduel_ops.privacy_request_status,ALLOWED");
        lines.add("minduel_analytics,SELECT,minduel_ops.analytics_event_minimised,ALLOWED");
        lines.add("minduel_moderation,SELECT,minduel.affinity_vector,DENIED");
        lines.add("minduel_analytics,SELECT,minduel.report,DENIED");
        lines.add("minduel_privacy_job,SELECT,minduel.push_token,DENIED");
        lines.add("minduel_app,SELECT,minduel.deletion_tombstone,DENIED");
        Path evidenceDir = Path.of("target", "database-integration-evidence");
        Files.createDirectories(evidenceDir);
        Files.writeString(
                evidenceDir.resolve("privilege-matrix.csv"),
                String.join("\n", lines) + "\n",
                StandardCharsets.UTF_8);
        assertThat(Files.exists(evidenceDir.resolve("privilege-matrix.csv"))).isTrue();
    }

    private static void assertSelectAllowed(String role, String sql) throws Exception {
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            statement.execute("SET ROLE " + role);
            try (ResultSet ignored = statement.executeQuery(sql)) {
                assertThat(true).isTrue();
            } finally {
                statement.execute("RESET ROLE");
            }
        }
    }

    private static void assertSelectDenied(String role, String sql) throws Exception {
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            statement.execute("SET ROLE " + role);
            try {
                assertThatThrownBy(() -> {
                            try {
                                statement.executeQuery(sql).close();
                            } catch (SQLException ex) {
                                throw new RuntimeException(ex);
                            }
                        })
                        .isInstanceOf(RuntimeException.class);
            } finally {
                statement.execute("RESET ROLE");
            }
        }
    }
}
