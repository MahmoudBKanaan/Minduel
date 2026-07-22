package com.minduel.privacy.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class DeletionTombstoneMigrationContractTest {
    @Test
    void definesMinimalHashedTombstoneWithRestrictedAccess() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V112__create_deletion_tombstone.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.deletion_tombstone",
                        "account_hash bytea not null",
                        "source_request_id uuid not null",
                        "uq_deletion_tombstone_account_hash",
                        "octet_length(account_hash) between 16 and 64",
                        "one-way",
                        "minduel_privacy_operator",
                        "revoke all on table minduel.deletion_tombstone from minduel_app")
                .doesNotContain("account_id uuid")
                .doesNotContain("email")
                .doesNotContain("plaintext");
    }
}
