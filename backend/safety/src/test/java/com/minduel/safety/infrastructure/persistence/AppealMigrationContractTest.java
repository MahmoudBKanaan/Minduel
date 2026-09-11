package com.minduel.safety.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AppealMigrationContractTest {
    @Test
    void definesEncryptedAppealsWithIndependentReviewForSignificantSanctions() throws Exception {
        String sql = Files.readString(Path.of("src", "main", "resources", "db", "migration", "V094__create_appeal.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.appeal",
                        "statement_ciphertext bytea not null",
                        "enforce_appeal_reviewer_separation",
                        "original_action in ('restriction', 'suspension', 'permanent_ban')",
                        "new.reviewer_id = original_actor",
                        "trg_appeal_reviewer_separation",
                        "idx_appeal_state_submitted")
                .doesNotContain("statement_plaintext");
    }
}
