package com.minduel.matchmaking.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class MatchReservationMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V061__create_match_reservation.sql");

    @Test
    void migrationDefinesCanonicalVersionedActivePairLease() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.match_reservation",
                        "account_a_id uuid not null",
                        "account_b_id uuid not null",
                        "competition_version_id uuid null",
                        "score_components jsonb not null",
                        "lease_version bigint not null",
                        "account_a_id <> account_b_id",
                        "account_a_id < account_b_id",
                        "state in ('reserved', 'accepted', 'released', 'expired')",
                        "create unique index uq_match_reservation_active_ordered_pair",
                        "where state in ('reserved', 'accepted')",
                        "idx_match_reservation_active_expiry",
                        "idx_match_reservation_active_account_a",
                        "idx_match_reservation_active_account_b");
    }
}
