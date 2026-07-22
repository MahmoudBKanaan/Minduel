package com.minduel.identity.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

final class IdentityRepositoryMigrations {
    private IdentityRepositoryMigrations() {}

    static void migrate(PostgreSQLContainer postgres, String locations) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(locations.split(","))
                .target("15")
                .load()
                .migrate();
    }
}
