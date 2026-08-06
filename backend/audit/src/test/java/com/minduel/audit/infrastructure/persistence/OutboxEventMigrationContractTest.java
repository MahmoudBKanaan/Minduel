package com.minduel.audit.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class OutboxEventMigrationContractTest {
    @Test
    void definesRedactedOutboxWithUnpublishedAvailableIndex() throws Exception {
        String sql = Files.readString(
                        Path.of("src", "main", "resources", "db", "migration", "V122__create_outbox_event.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.outbox_event",
                        "payload_json jsonb not null",
                        "outbox_event_payload_is_redacted",
                        "ck_outbox_event_payload_redacted",
                        "idx_outbox_event_unpublished_available",
                        "where published_at is null",
                        "redacted")
                .doesNotContain("token_ciphertext")
                .doesNotContain("email_plaintext");
    }
}
