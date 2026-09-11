package com.minduel.administration.infrastructure.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

final class AdministrationRepositoryMigrations {
    private AdministrationRepositoryMigrations() {}

    static void migrate(PostgreSQLContainer postgres) {
        Path root = repositoryRoot();
        migrate(postgres, root.resolve("backend/application/src/main/resources/db/migration"), "flyway_base", "0", "1");
        migrate(
                postgres,
                root.resolve("backend/identity/src/main/resources/db/migration"),
                "flyway_identity",
                "1",
                "15");
        migrateAdminIdentityBoundary(postgres, root);
        migrate(
                postgres,
                root.resolve("backend/administration/src/main/resources/db/migration"),
                "flyway_administration",
                "130",
                "132");
    }

    private static void migrateAdminIdentityBoundary(PostgreSQLContainer postgres, Path root) {
        Path temporaryLocation = null;
        try {
            temporaryLocation = Files.createTempDirectory("minduel-admin-identity-migration-");
            Files.copy(
                    root.resolve("backend/application/src/main/resources/db/migration/"
                            + "V158__admin_identity_and_session_boundary.sql"),
                    temporaryLocation.resolve("V158__admin_identity_and_session_boundary.sql"));
            migrate(postgres, temporaryLocation, "flyway_admin_identity", "157", "158");
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot prepare the admin identity migration fixture", exception);
        } finally {
            if (temporaryLocation != null) {
                try {
                    Files.deleteIfExists(temporaryLocation.resolve("V158__admin_identity_and_session_boundary.sql"));
                    Files.deleteIfExists(temporaryLocation);
                } catch (IOException exception) {
                    throw new IllegalStateException("Cannot remove the admin identity migration fixture", exception);
                }
            }
        }
    }

    private static void migrate(
            PostgreSQLContainer postgres, Path location, String table, String baseline, String target) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("filesystem:" + location.toString().replace('\\', '/'))
                .table(table)
                .baselineOnMigrate(true)
                .baselineVersion(baseline)
                .target(target)
                .load()
                .migrate();
    }

    private static Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isDirectory(current.resolve("backend/administration/src/main/resources/db/migration"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repository root");
    }
}
