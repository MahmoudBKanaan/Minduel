package com.minduel.administration.infrastructure.persistence;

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
        migrate(
                postgres,
                root.resolve("backend/administration/src/main/resources/db/migration"),
                "flyway_administration",
                "130",
                "132");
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
