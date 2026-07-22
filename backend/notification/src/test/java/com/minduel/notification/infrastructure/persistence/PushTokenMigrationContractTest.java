package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PushTokenMigrationContractTest {
    @Test
    void definesEncryptedPushTokensWithoutPlaintextLoggingSurface() throws Exception {
        String sql = Files.readString(Path.of(
                        "src", "main", "resources", "db", "migration", "V101__create_push_token.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.push_token",
                        "token_ciphertext bytea not null",
                        "token_lookup_hash bytea not null",
                        "unique (provider, token_lookup_hash)",
                        "uq_push_token_provider_lookup",
                        "never be logged",
                        "idx_push_token_account_active",
                        "idx_push_token_device")
                .doesNotContain("token_plaintext")
                .doesNotContain("token text")
                .doesNotContain("token varchar");
    }
}
