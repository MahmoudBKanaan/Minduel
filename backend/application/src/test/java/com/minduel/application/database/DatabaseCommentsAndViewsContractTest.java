package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class DatabaseCommentsAndViewsContractTest {
    @Test
    void classificationMigrationDocumentsEveryDomainTable() throws Exception {
        String sql = Files.readString(Path.of(
                        "src", "main", "resources", "db", "migration", "V150__database_comments_and_classification.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "data_class=",
                        "owner=",
                        "purpose=",
                        "retention_category=",
                        "('account'",
                        "('analytics_event'",
                        "('battle'",
                        "('privacy_request'",
                        "('audit_event'")
                .contains("comment on column minduel.assessment_response.answer")
                .contains("comment on column minduel.analytics_event.payload_json");
    }

    @Test
    void operationalViewsRestrictCrossDomainAccess() throws Exception {
        String sql = Files.readString(Path.of(
                        "src",
                        "main",
                        "resources",
                        "db",
                        "migration",
                        "V151__row_level_security_admin_views.sql"))
                .toLowerCase(Locale.ROOT);
        assertThat(sql)
                .contains(
                        "create schema if not exists minduel_ops",
                        "support_account_overview",
                        "moderation_queue",
                        "privacy_request_status",
                        "analytics_event_minimised",
                        "grant select on minduel_ops.moderation_queue to minduel_moderation",
                        "revoke all on table minduel.affinity_vector",
                        "revoke all on table minduel.deletion_tombstone",
                        "without encrypted note")
                .doesNotContain("grant select on all tables in schema minduel to minduel_moderation");
    }
}
