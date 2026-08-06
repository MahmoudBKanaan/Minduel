package com.minduel.application.database;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.flywaydb.core.Flyway;

/** Shared runtime-equivalent Flyway configuration for application database integration tests. */
final class DatabaseMigrationSupport {
    private DatabaseMigrationSupport() {}

    static Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null && !Files.exists(current.resolve("infrastructure/postgres/roles.sql"))) {
            current = current.getParent();
        }
        if (current == null) {
            throw new IllegalStateException("Cannot locate Minduel repository root");
        }
        return current;
    }

    static String[] flywayLocations() {
        // Matches spring.flyway.locations and proves that migrations contributed by every
        // dependency module JAR are visible through one shared runtime classpath location.
        return new String[] {"classpath:db/migration"};
    }

    static Flyway flyway(String jdbcUrl, String username, String password) {
        applyInfrastructurePrerequisites(jdbcUrl, username, password);
        return Flyway.configure()
                .dataSource(jdbcUrl, username, password)
                .locations(flywayLocations())
                .validateOnMigrate(true)
                .outOfOrder(false)
                .cleanDisabled(true)
                .load();
    }

    static void applyInfrastructurePrerequisites(String jdbcUrl, String username, String password) {
        Path init = repositoryRoot().resolve("infrastructure/postgres/init");
        try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
                Statement statement = connection.createStatement()) {
            // Match docker-entrypoint-initdb.d ordering: extensions and cluster roles exist before Flyway.
            statement.execute(Files.readString(init.resolve("001_extensions.sql")));
            statement.execute(Files.readString(init.resolve("002_roles.sql")));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to provision database migration prerequisites", exception);
        }
    }
}
