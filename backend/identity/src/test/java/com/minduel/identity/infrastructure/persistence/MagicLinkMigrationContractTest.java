package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class MagicLinkMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V015__create_magic_link.sql");

    @Test
    void migrationDefinesEncryptedAndHashedFieldsWithExpiryAndLanguageConstraints() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "email_lookup_hash bytea",
                        "email_ciphertext bytea",
                        "token_hash bytea",
                        "request_ip_hash bytea",
                        "unique (token_hash)",
                        "language in ('en', 'ar')",
                        "expires_at > requested_at",
                        "on minduel.magic_link (email_lookup_hash, expires_at)");
    }

    @Test
    void migrationContainsNoPlaintextEmailTokenOrIpColumns() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        Pattern plaintext = Pattern.compile("(?m)^\\s*(email|token|request_ip)\\s+(?:text|varchar|character)");

        assertThat(plaintext.matcher(sql).find()).isFalse();
    }
}
