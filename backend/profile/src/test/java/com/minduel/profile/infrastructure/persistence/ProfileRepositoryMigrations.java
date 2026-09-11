package com.minduel.profile.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

final class ProfileRepositoryMigrations {
    private ProfileRepositoryMigrations() {}

    static void migrate(PostgreSQLContainer postgres, String locations) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(locations.split(","))
                .target("36")
                .load()
                .migrate();
    }
}
