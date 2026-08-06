package com.minduel.consent.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

final class ConsentRepositoryMigrations {
    private ConsentRepositoryMigrations() {}

    static void migrate(PostgreSQLContainer postgres, String locations) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(locations.split(","))
                .target("24")
                .load()
                .migrate();
    }
}
