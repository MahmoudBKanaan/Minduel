package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PairExclusionMigrationContractTest {
    @Test
    void definesCanonicalOrderedActivePairExclusions() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V095__create_pair_exclusion.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.pair_exclusion",
                        "account_low uuid not null",
                        "account_high uuid not null",
                        "source_case_id uuid not null",
                        "active boolean not null",
                        "ck_pair_exclusion_canonical_order check (account_low < account_high)",
                        "uq_pair_exclusion_active_pair",
                        "where active",
                        "idx_pair_exclusion_active_expiry",
                        "idx_pair_exclusion_source_case")
                .doesNotContain("account_a")
                .doesNotContain("account_b");
    }
}
