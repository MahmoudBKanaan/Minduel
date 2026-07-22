package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class AdultEligibilityMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V024__create_adult_eligibility.sql");

    @Test
    void migrationDefinesMinimalEligibilityOutcomeAndOwnership() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "account_id uuid primary key",
                        "eligible boolean",
                        "method varchar(30)",
                        "verified_at timestamptz",
                        "expires_at timestamptz null",
                        "evidence_reference varchar(255) null",
                        "foreign key (account_id) references minduel.account (id)",
                        "idx_adult_eligibility_expires");
    }

    @Test
    void migrationContainsNoBirthDateColumn() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        Pattern birthDateColumn = Pattern.compile("(?m)^\\s*(birth_date|date_of_birth|dob)\\s+");

        assertThat(birthDateColumn.matcher(sql).find()).isFalse();
    }
}
