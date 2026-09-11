package com.minduel.assessment.infrastructure.persistence;

import java.nio.file.Files;
import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

public final class AssessmentRepositoryMigrations {
    private AssessmentRepositoryMigrations() {}

    public static void migrate(PostgreSQLContainer postgres, String locations) {
        String identityLocation = identityMigrationLocation();
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations((locations + "," + identityLocation).split(","))
                .target("49")
                .load()
                .migrate();
    }

    private static String identityMigrationLocation() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            for (Path candidate : new Path[] {
                current.resolve("backend/identity/src/main/resources/db/migration"),
                current.resolve("identity/src/main/resources/db/migration")
            }) {
                if (Files.isDirectory(candidate)) {
                    return "filesystem:" + candidate.toString().replace('\\', '/');
                }
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate identity database migrations");
    }
}
