package com.minduel.application.database;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;

/** Shared Flyway location discovery for application-level database integration tests. */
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

    static Path backendRoot() {
        Path root = repositoryRoot();
        Path backend = root.resolve("backend");
        if (Files.isDirectory(backend)) {
            return backend;
        }
        // When cwd is backend/application
        Path parentBackend = Path.of("").toAbsolutePath().getParent();
        if (parentBackend != null && Files.isDirectory(parentBackend.resolve("identity"))) {
            return parentBackend;
        }
        throw new IllegalStateException("Cannot locate backend module root");
    }

    static String[] flywayLocations() {
        Path backend = backendRoot();
        List<String> locations = new ArrayList<>();
        String[] modules = {
            "application",
            "identity",
            "consent",
            "profile",
            "assessment",
            "catalogue",
            "matchmaking",
            "battle",
            "progression",
            "safety",
            "notification",
            "privacy",
            "audit",
            "administration",
            "analytics"
        };
        for (String module : modules) {
            Path migration = backend.resolve(module).resolve("src/main/resources/db/migration");
            if (Files.isDirectory(migration)) {
                locations.add(
                        "filesystem:" + migration.toAbsolutePath().toString().replace('\\', '/'));
            }
        }
        if (locations.isEmpty()) {
            throw new IllegalStateException("No Flyway migration directories discovered");
        }
        return locations.toArray(String[]::new);
    }

    static Flyway flyway(String jdbcUrl, String username, String password) {
        ensureInfrastructureRoles(jdbcUrl, username, password);
        return Flyway.configure()
                .dataSource(jdbcUrl, username, password)
                .locations(flywayLocations())
                .load();
    }

    static void ensureInfrastructureRoles(String jdbcUrl, String username, String password) {
        try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
                Statement statement = connection.createStatement()) {
            for (String role : List.of(
                    "minduel_migrator",
                    "minduel_app",
                    "minduel_readonly",
                    "minduel_moderation",
                    "minduel_privacy_job",
                    "minduel_analytics")) {
                statement.execute("DO $role$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '"
                        + role
                        + "') THEN CREATE ROLE "
                        + role
                        + " NOLOGIN; END IF; END $role$");
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to provision isolated database test roles", exception);
        }
    }
}
