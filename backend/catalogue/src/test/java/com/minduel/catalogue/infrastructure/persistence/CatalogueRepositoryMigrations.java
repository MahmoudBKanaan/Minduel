package com.minduel.catalogue.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.testcontainers.postgresql.PostgreSQLContainer;

final class CatalogueRepositoryMigrations {
    private CatalogueRepositoryMigrations() {}

    static void migrate(PostgreSQLContainer postgres, String locations) {
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(locations.split(","))
                // Catalogue-owned migrations currently end at V066 (V061–V064 live in matchmaking).
                .target("66")
                .load()
                .migrate();
    }
}
