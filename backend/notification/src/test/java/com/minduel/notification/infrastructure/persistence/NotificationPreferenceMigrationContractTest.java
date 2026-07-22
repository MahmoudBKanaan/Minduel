package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class NotificationPreferenceMigrationContractTest {
    @Test
    void definesPreferencesWithMandatorySecurityConstraint() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V102__create_notification_preference.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.notification_preference",
                        "account_id uuid primary key",
                        "match_enabled boolean not null",
                        "security_enabled boolean not null",
                        "moderation_enabled boolean not null",
                        "operations_enabled boolean not null",
                        "marketing_enabled boolean not null",
                        "version bigint not null",
                        "ck_notification_preference_security_required check (security_enabled = true)",
                        "idx_notification_preference_updated",
                        "cannot be disabled")
                .doesNotContain("security_enabled boolean not null default false");
    }
}
