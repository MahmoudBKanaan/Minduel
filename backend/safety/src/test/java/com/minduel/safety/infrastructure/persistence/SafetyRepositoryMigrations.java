package com.minduel.safety.infrastructure.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

final class SafetyRepositoryMigrations {
    private SafetyRepositoryMigrations() {}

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
                root.resolve("backend/assessment/src/main/resources/db/migration"),
                "flyway_assessment",
                "40",
                "49");
        migrate(
                postgres,
                root.resolve("backend/catalogue/src/main/resources/db/migration"),
                "flyway_catalogue",
                "50",
                "66");
        migrate(
                postgres,
                root.resolve("backend/matchmaking/src/main/resources/db/migration"),
                "flyway_matchmaking",
                "60",
                "64");
        migrate(postgres, root.resolve("backend/battle/src/main/resources/db/migration"), "flyway_battle", "70", "78");
        migrate(postgres, root.resolve("backend/safety/src/main/resources/db/migration"), "flyway_safety", "90", "95");
    }

    static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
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
            if (Files.isDirectory(current.resolve("backend/safety/src/main/resources/db/migration"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repository root");
    }
}
