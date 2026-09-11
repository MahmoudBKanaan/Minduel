package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class LegalHoldMigrationContractTest {
    @Test
    void migrationRequiresScopedExpiringReviewedHoldAndAppendOnlyAudit() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration/V114__create_legal_hold.sql"))
                .toLowerCase();
        assertThat(sql)
                .contains("cardinality(scope) between 1 and 100")
                .contains("not ('*' = any(scope))")
                .contains("not ('global' = any(scope))")
                .contains("expires_at <= starts_at + interval '366 days'")
                .contains("next_review_at <= starts_at + interval '90 days'")
                .contains("legal_hold_audit")
                .contains("before update or delete");
    }
}
