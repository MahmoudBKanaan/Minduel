package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class IdentityProviderMigrationContractTest {
    private static final Path MIGRATION =
            Path.of("src", "main", "resources", "db", "migration", "V012__create_identity_provider.sql");

    @Test
    void migrationDefinesOwnershipUniquenessAndLookupIndex() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);

        assertThat(sql)
                .contains(
                        "create table minduel.identity_provider",
                        "foreign key (account_id) references minduel.account (id)",
                        "unique (issuer, subject)",
                        "create index idx_identity_provider_account_id");
    }

    @Test
    void migrationPermitsOnlyCiphertextEmailStorage() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase(Locale.ROOT);
        Pattern plaintextColumn = Pattern.compile("(?m)^\\s*email\\s+(?:var)?char|^\\s*email\\s+text");

        assertThat(sql).contains("email_ciphertext bytea");
        assertThat(plaintextColumn.matcher(sql).find()).isFalse();
    }
}
