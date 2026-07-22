package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class NotificationDeliveryMigrationContractTest {
    @Test
    void definesDeliveryLedgerWithoutSensitivePayloadPersistence() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V103__create_notification_delivery.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.notification_delivery",
                        "event_id uuid not null",
                        "template_key varchar(100) not null",
                        "language char(2) not null",
                        "status varchar(20) not null",
                        "unique (event_id, account_id)",
                        "uq_notification_delivery_event_account",
                        "idx_notification_delivery_account_created",
                        "no message body")
                .doesNotContain("payload")
                .doesNotContain("body")
                .doesNotContain("token_ciphertext")
                .doesNotContain("speech")
                .doesNotContain("score");
    }
}
