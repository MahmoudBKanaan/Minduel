package com.minduel.analytics.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AnalyticsEventMigrationContractTest {
    @Test
    void definesBoundedRedactedAnalyticsEventsWithoutSensitiveKeys() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V141__create_analytics_event.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create table minduel.analytics_event",
                        "account_pseudonym uuid null",
                        "event_name varchar(100) not null",
                        "schema_version int not null",
                        "payload_json jsonb not null",
                        "consent_class varchar(20) not null",
                        "analytics_event_payload_is_redacted",
                        "ck_analytics_event_payload_redacted",
                        "ck_analytics_event_payload_bounded",
                        "octet_length(convert_to(payload_json::text, 'utf8')) <= 8192",
                        "'vector'",
                        "'answer'",
                        "'reportnote'",
                        "idx_analytics_event_name_occurred")
                .doesNotContain("account_id uuid")
                .doesNotContain("raw_answer")
                .doesNotContain("affinity_vector");
    }
}
