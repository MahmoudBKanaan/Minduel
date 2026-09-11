package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class DatabaseBootstrapTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_bootstrap")
            .withUsername("postgres")
            .withPassword("test-only");

    @BeforeAll
    static void migrateEmptyDatabase() throws Exception {
        // Roles are cluster-level infrastructure prerequisites for migrations
        // that install least-privilege grants.
        DatabaseMigrationSupport.applyInfrastructurePrerequisites(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());

        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(repositoryRoot().resolve("infrastructure/postgres/roles.sql")));
        }
    }

    @AfterAll
    static void verifyContainerLifecycleIsOwnedByTestcontainers() {
        assertThat(postgres.getDockerImageName()).contains("pg18");
    }

    @Test
    void extensionsAndRolesExist() throws Exception {
        assertThat(queryNames("SELECT extname FROM pg_extension WHERE extname IN ('vector', 'pgcrypto')"))
                .containsExactlyInAnyOrder("vector", "pgcrypto");
        assertThat(queryNames("SELECT rolname FROM pg_roles WHERE rolname LIKE 'minduel_%'"))
                .contains(
                        "minduel_migrator",
                        "minduel_app",
                        "minduel_readonly",
                        "minduel_moderation",
                        "minduel_privacy_job",
                        "minduel_analytics");
    }

    @Test
    void accountTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='account'"))
                .containsExactly("account");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='account'"))
                .contains("account_pkey", "ck_account_status", "ck_account_version_nonnegative");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='account'"))
                .contains("account_pkey", "idx_account_status");
    }

    @Test
    void identityProviderTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='identity_provider'"))
                .containsExactly("identity_provider");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='identity_provider'"))
                .contains(
                        "identity_provider_pkey",
                        "fk_identity_provider_account",
                        "uq_identity_provider_issuer_subject",
                        "ck_identity_provider_issuer_not_blank",
                        "ck_identity_provider_subject_not_blank");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='identity_provider'"))
                .contains(
                        "identity_provider_pkey",
                        "uq_identity_provider_issuer_subject",
                        "idx_identity_provider_account_id");
    }

    @Test
    void deviceTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='device'"))
                .containsExactly("device");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='device'"))
                .contains("device_pkey", "fk_device_account", "uq_device_id_account");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='device'"))
                .contains("device_pkey", "uq_device_id_account", "idx_device_account_last_seen");
    }

    @Test
    void sessionTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='session'"))
                .containsExactly("session");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='session'"))
                .contains(
                        "session_pkey",
                        "fk_session_account",
                        "fk_session_device",
                        "fk_session_owned_device",
                        "uq_session_family_refresh_hash");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='session'"))
                .contains(
                        "session_pkey",
                        "uq_session_family_refresh_hash",
                        "idx_session_account_expires",
                        "idx_session_device_id");
    }

    @Test
    void magicLinkTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='magic_link'"))
                .containsExactly("magic_link");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='magic_link'"))
                .contains(
                        "magic_link_pkey",
                        "uq_magic_link_token_hash",
                        "ck_magic_link_expiry_after_request",
                        "ck_magic_link_language");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='magic_link'"))
                .contains("magic_link_pkey", "uq_magic_link_token_hash", "idx_magic_link_email_lookup_expires");
    }

    @Test
    void policyDocumentTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='policy_document'"))
                .containsExactly("policy_document");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='policy_document'"))
                .contains(
                        "policy_document_pkey",
                        "fk_policy_document_creator",
                        "fk_policy_document_approver",
                        "uq_policy_document_type_version",
                        "ck_policy_document_author_approver_separation");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='policy_document'"))
                .contains(
                        "policy_document_pkey",
                        "uq_policy_document_type_version",
                        "idx_policy_document_lifecycle_effective");
    }

    @Test
    void policyLocalisationTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='policy_localisation'"))
                .containsExactly("policy_localisation");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='policy_localisation'"))
                .contains(
                        "policy_localisation_pkey",
                        "fk_policy_localisation_document",
                        "uq_policy_localisation_document_language",
                        "ck_policy_localisation_language",
                        "ck_policy_localisation_body_hash_sha256");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='policy_localisation'"))
                .contains("policy_localisation_pkey", "uq_policy_localisation_document_language");
    }

    @Test
    void consentRecordTableConstraintsIndexesAndImmutabilityTriggersExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='consent_record'"))
                .containsExactly("consent_record");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='consent_record'"))
                .contains(
                        "consent_record_pkey",
                        "fk_consent_record_account",
                        "fk_consent_record_policy_document",
                        "ck_consent_record_decision",
                        "ck_consent_record_evidence_object");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='consent_record'"))
                .contains("consent_record_pkey", "idx_consent_record_account_type_recorded");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='consent_record'"))
                .contains("consent_record_reject_update", "consent_record_reject_delete");
    }

    @Test
    void adultEligibilityTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='adult_eligibility'"))
                .containsExactly("adult_eligibility");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='adult_eligibility'"))
                .contains(
                        "adult_eligibility_pkey",
                        "fk_adult_eligibility_account",
                        "ck_adult_eligibility_expiry_after_verification");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='adult_eligibility'"))
                .contains("adult_eligibility_pkey", "idx_adult_eligibility_expires");
    }

    @Test
    void avatarTableConstraintsIndexesAndProtectionTriggerExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='avatar'"))
                .containsExactly("avatar");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='avatar'"))
                .contains(
                        "avatar_pkey", "uq_avatar_id_version", "ck_avatar_lifecycle", "ck_avatar_content_hash_sha256");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='avatar'"))
                .contains("avatar_pkey", "uq_avatar_id_version", "idx_avatar_lifecycle");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='avatar'"))
                .contains("avatar_protect_active_asset");
    }

    @Test
    void participantProfileTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='participant_profile'"))
                .containsExactly("participant_profile");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='participant_profile'"))
                .contains(
                        "participant_profile_pkey",
                        "fk_participant_profile_account",
                        "fk_participant_profile_avatar",
                        "ck_participant_profile_language",
                        "ck_participant_profile_version_nonnegative");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='participant_profile'"))
                .contains(
                        "participant_profile_pkey",
                        "uq_participant_profile_active_alias_canonical",
                        "idx_participant_profile_avatar_id");
    }

    @Test
    void profileSettingTableConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='profile_setting'"))
                .containsExactly("profile_setting");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='profile_setting'"))
                .contains(
                        "profile_setting_pkey",
                        "fk_profile_setting_account",
                        "uq_profile_setting_account_field",
                        "ck_profile_setting_field_name_not_blank");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='profile_setting'"))
                .contains("profile_setting_pkey", "uq_profile_setting_account_field");
    }

    @Test
    void contentBoundaryTableConstraintsIndexesAndUpdateTriggerExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='content_boundary'"))
                .containsExactly("content_boundary");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='content_boundary'"))
                .contains(
                        "content_boundary_pkey",
                        "fk_content_boundary_account",
                        "uq_content_boundary_account_code",
                        "ck_content_boundary_code_not_blank");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='content_boundary'"))
                .contains("content_boundary_pkey", "uq_content_boundary_account_code");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='content_boundary'"))
                .contains("content_boundary_set_updated_at");
    }

    @Test
    void aliasHistoryTableConstraintsAndRestrictedRetentionIndexExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='alias_history'"))
                .containsExactly("alias_history");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='alias_history'"))
                .contains(
                        "alias_history_pkey",
                        "fk_alias_history_account",
                        "ck_alias_history_ciphertext_not_empty",
                        "ck_alias_history_lookup_hash_not_empty",
                        "ck_alias_history_reason_not_blank");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='alias_history'"))
                .contains("alias_history_pkey", "idx_alias_history_account_changed");
    }

    @Test
    void blockEdgeTableConstraintsAndBidirectionalIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='block_edge'"))
                .containsExactly("block_edge");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='block_edge'"))
                .contains(
                        "block_edge_pkey",
                        "fk_block_edge_blocker",
                        "fk_block_edge_blocked",
                        "ck_block_edge_distinct_accounts",
                        "ck_block_edge_context_type",
                        "ck_block_edge_removal_after_creation");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='block_edge'"))
                .contains(
                        "block_edge_pkey",
                        "uq_block_edge_active_pair",
                        "idx_block_edge_active_blocker",
                        "idx_block_edge_active_blocked");
    }

    @Test
    void affinityDimensionTableRangeAndStableKeyConstraintsExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='affinity_dimension'"))
                .containsExactly("affinity_dimension");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='affinity_dimension'"))
                .contains(
                        "affinity_dimension_pkey",
                        "ck_affinity_dimension_id_range",
                        "uq_affinity_dimension_stable_key",
                        "ck_affinity_dimension_version_positive");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='affinity_dimension'"))
                .contains("affinity_dimension_pkey", "uq_affinity_dimension_stable_key");
    }

    @Test
    void assessmentVersionTableGovernanceConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='assessment_version'"))
                .containsExactly("assessment_version");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='assessment_version'"))
                .contains(
                        "assessment_version_pkey",
                        "fk_assessment_version_approver",
                        "uq_assessment_version_semantic_version",
                        "ck_assessment_version_active_item_count",
                        "ck_assessment_version_active_approval",
                        "ck_assessment_version_content_hash_sha256");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='assessment_version'"))
                .contains(
                        "assessment_version_pkey",
                        "uq_assessment_version_semantic_version",
                        "idx_assessment_version_lifecycle");
    }

    @Test
    void assessmentItemTableVersionConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='assessment_item'"))
                .containsExactly("assessment_item");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='assessment_item'"))
                .contains(
                        "assessment_item_pkey",
                        "fk_assessment_item_version",
                        "uq_assessment_item_version_stable_key",
                        "uq_assessment_item_version_ordinal",
                        "ck_assessment_item_ordinal_range",
                        "ck_assessment_item_quality_range");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='assessment_item'"))
                .contains(
                        "assessment_item_pkey",
                        "uq_assessment_item_version_stable_key",
                        "uq_assessment_item_version_ordinal");
    }

    @Test
    void assessmentItemLocalisationTableLanguageConstraintsAndIndexExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='assessment_item_localisation'"))
                .containsExactly("assessment_item_localisation");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='assessment_item_localisation'"))
                .contains(
                        "assessment_item_localisation_pkey",
                        "fk_assessment_item_localisation_item",
                        "fk_assessment_item_localisation_reviewer",
                        "uq_assessment_item_localisation_item_language",
                        "ck_assessment_item_localisation_language",
                        "ck_assessment_item_localisation_wording_hash_sha256");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='assessment_item_localisation'"))
                .contains("assessment_item_localisation_pkey", "uq_assessment_item_localisation_item_language");
    }

    @Test
    void itemWeightTableCompositeKeyRangeAndPublicationTriggersExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='item_weight'"))
                .containsExactly("item_weight");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='item_weight'"))
                .contains("pk_item_weight", "fk_item_weight_item", "fk_item_weight_dimension", "ck_item_weight_range");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='item_weight'"))
                .contains("pk_item_weight");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' "
                        + "AND event_object_table IN ('assessment_version', 'item_weight')"))
                .contains("assessment_version_validate_item_weights", "item_weight_protect_published");
    }

    @Test
    void consistencyPairTableConstraintsIndexesAndVersionTriggerExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='consistency_pair'"))
                .containsExactly("consistency_pair");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='consistency_pair'"))
                .contains(
                        "consistency_pair_pkey",
                        "fk_consistency_pair_version",
                        "fk_consistency_pair_first_item",
                        "fk_consistency_pair_second_item",
                        "uq_consistency_pair_version_items",
                        "ck_consistency_pair_items_differ",
                        "ck_consistency_pair_relation",
                        "ck_consistency_pair_weight_range");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='consistency_pair'"))
                .contains(
                        "consistency_pair_pkey",
                        "uq_consistency_pair_version_items",
                        "idx_consistency_pair_assessment_version",
                        "idx_consistency_pair_first_item",
                        "idx_consistency_pair_second_item");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='consistency_pair'"))
                .contains("consistency_pair_validate_version");
    }

    @Test
    void assessmentProgressTableStateConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='assessment_progress'"))
                .containsExactly("assessment_progress");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='assessment_progress'"))
                .contains(
                        "assessment_progress_pkey",
                        "fk_assessment_progress_account",
                        "fk_assessment_progress_version",
                        "ck_assessment_progress_status",
                        "ck_assessment_progress_last_ordinal",
                        "ck_assessment_progress_completed_state");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='assessment_progress'"))
                .contains(
                        "assessment_progress_pkey",
                        "uq_assessment_progress_active_account_version",
                        "idx_assessment_progress_account_updated");
    }

    @Test
    void assessmentResponseTableBinaryIdempotencyConstraintsAndScopeTriggerExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='assessment_response'"))
                .containsExactly("assessment_response");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='assessment_response'"))
                .contains(
                        "assessment_response_pkey",
                        "fk_assessment_response_progress",
                        "fk_assessment_response_item",
                        "ck_assessment_response_answer",
                        "uq_assessment_response_progress_item",
                        "uq_assessment_response_progress_command");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='assessment_response'"))
                .contains(
                        "assessment_response_pkey",
                        "uq_assessment_response_progress_item",
                        "uq_assessment_response_progress_command");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='assessment_response'"))
                .contains("assessment_response_validate_scope");
    }

    @Test
    void affinityVectorTableDimensionsConfidenceAndCurrentIndexExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='affinity_vector'"))
                .containsExactly("affinity_vector");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='affinity_vector'"))
                .contains(
                        "affinity_vector_pkey",
                        "fk_affinity_vector_account",
                        "fk_affinity_vector_assessment_version",
                        "ck_affinity_vector_dimensions",
                        "ck_affinity_vector_value_range",
                        "ck_affinity_vector_confidence_length",
                        "ck_affinity_vector_confidence_range",
                        "ck_affinity_vector_quality_flags_object");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='affinity_vector'"))
                .contains(
                        "affinity_vector_pkey",
                        "uq_affinity_vector_current_account",
                        "idx_affinity_vector_account_created",
                        "idx_affinity_vector_matching_current");
    }

    @Test
    void competitionTableStableIdentityConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='competition'"))
                .containsExactly("competition");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='competition'"))
                .contains(
                        "competition_pkey",
                        "uq_competition_stable_key",
                        "ck_competition_stable_key_not_blank",
                        "ck_competition_retired_after_created");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='competition'"))
                .contains("competition_pkey", "uq_competition_stable_key", "idx_competition_active_created");
    }

    @Test
    void competitionVersionTableGovernanceConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='competition_version'"))
                .containsExactly("competition_version");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='competition_version'"))
                .contains(
                        "competition_version_pkey",
                        "fk_competition_version_competition",
                        "fk_competition_version_author",
                        "fk_competition_version_approver",
                        "uq_competition_version_identity",
                        "ck_competition_version_language",
                        "ck_competition_version_author_approver_separation",
                        "ck_competition_version_active_approval");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='competition_version'"))
                .contains(
                        "competition_version_pkey",
                        "uq_competition_version_identity",
                        "idx_competition_version_lifecycle_language");
    }

    @Test
    void competitionLocalisationTableLimitsAndSearchIndexExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='competition_localisation'"))
                .containsExactly("competition_localisation");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='competition_localisation'"))
                .contains(
                        "competition_localisation_pkey",
                        "fk_competition_localisation_version",
                        "ck_competition_localisation_title_length",
                        "ck_competition_localisation_description_length",
                        "ck_competition_localisation_examples",
                        "ck_competition_localisation_warnings");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='competition_localisation'"))
                .contains("competition_localisation_pkey", "idx_competition_localisation_search");
    }

    @Test
    void competitionVectorTableDimensionsAndActivationGuardExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='competition_vector'"))
                .containsExactly("competition_vector");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='competition_vector'"))
                .contains(
                        "competition_vector_pkey",
                        "fk_competition_vector_version",
                        "ck_competition_vector_dimensions",
                        "ck_competition_vector_algorithm_version_not_blank");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='competition_vector'"))
                .contains("competition_vector_pkey");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' "
                        + "AND event_object_table='competition_vector'"))
                .contains("trg_competition_vector_immutable_after_activation");
    }

    @Test
    void questionTableStableIdentityConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='question'"))
                .containsExactly("question");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='question'"))
                .contains(
                        "question_pkey",
                        "uq_question_stable_key",
                        "ck_question_stable_key_not_blank",
                        "ck_question_retired_after_created");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='question'"))
                .contains("question_pkey", "uq_question_stable_key", "idx_question_active_created");
    }

    @Test
    void questionVersionTableGovernanceConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='question_version'"))
                .containsExactly("question_version");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='question_version'"))
                .contains(
                        "question_version_pkey",
                        "fk_question_version_question",
                        "fk_question_version_author",
                        "fk_question_version_approver",
                        "uq_question_version_identity",
                        "ck_question_version_language",
                        "ck_question_version_lifecycle",
                        "ck_question_version_author_approver_separation",
                        "ck_question_version_active_approval");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='question_version'"))
                .contains(
                        "question_version_pkey",
                        "uq_question_version_identity",
                        "idx_question_version_lifecycle_language");
    }

    @Test
    void questionLocalisationPlainTextConstraintsExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='question_localisation'"))
                .containsExactly("question_localisation");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='question_localisation'"))
                .contains(
                        "question_localisation_pkey",
                        "fk_question_localisation_version",
                        "ck_question_localisation_wording_nonempty",
                        "ck_question_localisation_tags_array",
                        "ck_question_localisation_wording_no_html",
                        "ck_question_localisation_explanation_no_html",
                        "ck_question_localisation_tags_no_html");
    }

    @Test
    void questionAffinityTargetVectorOrNeutralConstraintsExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='question_affinity_target'"))
                .containsExactly("question_affinity_target");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='question_affinity_target'"))
                .contains(
                        "question_affinity_target_pkey",
                        "fk_question_affinity_target_version",
                        "ck_question_affinity_target_vector_or_neutral",
                        "ck_question_affinity_target_algorithm_version_not_blank");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='question_affinity_target'"))
                .contains("question_affinity_target_pkey");
    }

    @Test
    void competitionQuestionWeightsConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='competition_question'"))
                .containsExactly("competition_question");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='competition_question'"))
                .contains(
                        "competition_question_pkey",
                        "fk_competition_question_competition_version",
                        "fk_competition_question_question_version",
                        "ck_competition_question_weight");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='competition_question'"))
                .contains("competition_question_pkey", "idx_competition_question_question_version");
    }

    @Test
    void questionExposureUniquenessAndRecencyIndexExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='question_exposure'"))
                .containsExactly("question_exposure");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='question_exposure'"))
                .contains(
                        "question_exposure_pkey",
                        "fk_question_exposure_account",
                        "fk_question_exposure_question_version",
                        "uq_question_exposure_account_question_battle");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='question_exposure'"))
                .contains(
                        "question_exposure_pkey",
                        "uq_question_exposure_account_question_battle",
                        "idx_question_exposure_account_exposed");
    }

    @Test
    void matchReservationLeaseConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='match_reservation'"))
                .containsExactly("match_reservation");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='match_reservation'"))
                .contains(
                        "match_reservation_pkey",
                        "fk_match_reservation_account_a",
                        "fk_match_reservation_account_b",
                        "ck_match_reservation_distinct_accounts",
                        "ck_match_reservation_ordered_pair",
                        "ck_match_reservation_state",
                        "ck_match_reservation_expiry_after_reservation");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='match_reservation'"))
                .contains(
                        "match_reservation_pkey",
                        "uq_match_reservation_active_ordered_pair",
                        "idx_match_reservation_active_expiry",
                        "idx_match_reservation_active_account_a",
                        "idx_match_reservation_active_account_b");
    }

    @Test
    void battleAuthorityConstraintsRuleGuardAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='battle'"))
                .containsExactly("battle");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='battle'"))
                .contains(
                        "battle_pkey",
                        "uq_battle_match_reservation",
                        "fk_battle_match_reservation",
                        "fk_battle_competition_version",
                        "ck_battle_language",
                        "ck_battle_state",
                        "ck_battle_current_round",
                        "ck_battle_sequence_nonnegative",
                        "ck_battle_version_nonnegative",
                        "ck_battle_final_timestamp");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='battle'"))
                .contains("battle_pkey", "uq_battle_match_reservation", "idx_battle_state_created");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='battle'"))
                .contains("trg_battle_final_rule_versions_immutable");
    }

    @Test
    void battleParticipantConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='battle_participant'"))
                .containsExactly("battle_participant");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='battle_participant'"))
                .contains(
                        "battle_participant_pkey",
                        "fk_battle_participant_battle",
                        "fk_battle_participant_account",
                        "uq_battle_participant_seat",
                        "uq_battle_participant_account",
                        "ck_battle_participant_seat",
                        "ck_battle_participant_alias_not_blank",
                        "ck_battle_participant_left_after_joined");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='battle_participant'"))
                .contains(
                        "battle_participant_pkey",
                        "uq_battle_participant_seat",
                        "uq_battle_participant_account",
                        "idx_battle_participant_account_battle");
    }

    @Test
    void battleRoundConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='battle_round'"))
                .containsExactly("battle_round");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='battle_round'"))
                .contains(
                        "battle_round_pkey",
                        "fk_battle_round_battle",
                        "fk_battle_round_question_version",
                        "uq_battle_round_number",
                        "ck_battle_round_number",
                        "ck_battle_round_first_speaker",
                        "ck_battle_round_state",
                        "ck_battle_round_completion",
                        "ck_battle_round_time_order");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='battle_round'"))
                .contains(
                        "battle_round_pkey",
                        "uq_battle_round_number",
                        "idx_battle_round_battle_state",
                        "idx_battle_round_question_version");
    }

    @Test
    void answerTurnConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='answer_turn'"))
                .containsExactly("answer_turn");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='answer_turn'"))
                .contains(
                        "answer_turn_pkey",
                        "fk_answer_turn_battle_round",
                        "fk_answer_turn_speaker_participant",
                        "uq_answer_turn_round_ordinal",
                        "ck_answer_turn_ordinal",
                        "ck_answer_turn_state",
                        "ck_answer_turn_started_state",
                        "ck_answer_turn_completed_state",
                        "ck_answer_turn_time_order",
                        "ck_answer_turn_timeout_state");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='answer_turn'"))
                .contains("answer_turn_pkey", "uq_answer_turn_round_ordinal", "idx_answer_turn_speaker_state");
    }

    @Test
    void peerScoreConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='peer_score'"))
                .containsExactly("peer_score");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='peer_score'"))
                .contains(
                        "peer_score_pkey",
                        "fk_peer_score_battle",
                        "fk_peer_score_battle_round",
                        "fk_peer_score_answer_turn",
                        "fk_peer_score_scorer",
                        "fk_peer_score_recipient",
                        "ck_peer_score_range",
                        "ck_peer_score_distinct_participants",
                        "ck_peer_score_lock_order",
                        "ck_peer_score_reveal_order",
                        "uq_peer_score_battle_round_scorer",
                        "uq_peer_score_client_command");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='peer_score'"))
                .contains(
                        "peer_score_pkey",
                        "uq_peer_score_battle_round_scorer",
                        "uq_peer_score_client_command",
                        "idx_peer_score_recipient_round",
                        "idx_peer_score_battle_reveal");
    }

    @Test
    void fairnessResponseConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='fairness_response'"))
                .containsExactly("fairness_response");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='fairness_response'"))
                .contains(
                        "fairness_response_pkey", "fk_fairness_response_peer_score",
                        "fk_fairness_response_recipient", "uq_fairness_response_peer_score",
                        "ck_fairness_response_value", "ck_fairness_response_strike");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='fairness_response'"))
                .contains(
                        "fairness_response_pkey",
                        "uq_fairness_response_peer_score",
                        "uq_fairness_response_client_command",
                        "idx_fairness_response_recipient_submitted");
    }

    @Test
    void battleStateEventConstraintsTriggersAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='battle_state_event'"))
                .containsExactly("battle_state_event");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='battle_state_event'"))
                .contains(
                        "battle_state_event_pkey",
                        "fk_battle_state_event_battle",
                        "uq_battle_state_event_sequence",
                        "ck_battle_state_event_sequence",
                        "ck_battle_state_event_type",
                        "ck_battle_state_event_payload_object",
                        "ck_battle_state_event_payload_redacted");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='battle_state_event'"))
                .contains(
                        "battle_state_event_pkey",
                        "uq_battle_state_event_sequence",
                        "idx_battle_state_event_battle_occurred",
                        "idx_battle_state_event_correlation");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='battle_state_event'"))
                .contains("trg_battle_state_event_immutable");
    }

    @Test
    void battleResultConstraintsTriggersAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='battle_result'"))
                .containsExactly("battle_result");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='battle_result'"))
                .contains(
                        "battle_result_pkey",
                        "uq_battle_result_battle",
                        "fk_battle_result_battle",
                        "fk_battle_result_winner",
                        "ck_battle_result_outcome",
                        "ck_battle_result_rule_version",
                        "ck_battle_result_raw_scores",
                        "ck_battle_result_strikes",
                        "ck_battle_result_penalties",
                        "ck_battle_result_adjusted_scores",
                        "ck_battle_result_adjustment",
                        "ck_battle_result_winner");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='battle_result'"))
                .contains(
                        "battle_result_pkey", "uq_battle_result_battle",
                        "idx_battle_result_winner_finalised", "idx_battle_result_finalised");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='battle_result'"))
                .contains("trg_battle_result_immutable");
    }

    @Test
    void participantProgressionConstraintsTriggerAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='participant_progression'"))
                .containsExactly("participant_progression");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='participant_progression'"))
                .contains(
                        "participant_progression_pkey",
                        "fk_participant_progression_account",
                        "ck_participant_progression_experience",
                        "ck_participant_progression_title",
                        "ck_participant_progression_version");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='participant_progression'"))
                .contains("participant_progression_pkey", "idx_participant_progression_title_experience");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' "
                        + "AND event_object_table='participant_progression'"))
                .contains("participant_progression_set_updated_at");
    }

    @Test
    void experienceAwardConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='experience_award'"))
                .containsExactly("experience_award");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='experience_award'"))
                .contains(
                        "experience_award_pkey", "fk_experience_award_battle",
                        "fk_experience_award_account", "uq_experience_award_battle_account",
                        "ck_experience_award_amount", "ck_experience_award_totals",
                        "ck_experience_award_total_change", "ck_experience_award_status",
                        "ck_experience_award_rule_version", "ck_experience_award_applied_time");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='experience_award'"))
                .contains(
                        "experience_award_pkey",
                        "uq_experience_award_battle_account",
                        "idx_experience_award_account_created",
                        "idx_experience_award_status_created");
    }

    @Test
    void progressionIntegrityActionConstraintsTriggersAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='progression_integrity_action'"))
                .containsExactly("progression_integrity_action");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='progression_integrity_action'"))
                .contains(
                        "progression_integrity_action_pkey",
                        "fk_progression_integrity_action_award",
                        "fk_progression_integrity_action_requester",
                        "fk_progression_integrity_action_approver",
                        "ck_progression_integrity_action_value",
                        "ck_progression_integrity_action_reason",
                        "ck_progression_integrity_action_dual_approval",
                        "ck_progression_integrity_action_separation");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' "
                        + "AND tablename='progression_integrity_action'"))
                .contains(
                        "progression_integrity_action_pkey",
                        "idx_progression_integrity_action_award_created",
                        "idx_progression_integrity_action_requester_created");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' "
                        + "AND event_object_table='progression_integrity_action'"))
                .contains("trg_progression_integrity_action_immutable");
    }

    @Test
    void reportConstraintsAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='report'"))
                .containsExactly("report");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='report'"))
                .contains(
                        "report_pkey",
                        "fk_report_reporter",
                        "fk_report_target",
                        "fk_report_battle",
                        "ck_report_distinct_accounts",
                        "ck_report_reason",
                        "ck_report_severity",
                        "ck_report_status");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='report'"))
                .contains(
                        "report_pkey", "idx_report_status_severity_created",
                        "idx_report_target_created", "idx_report_battle");
    }

    @Test
    void moderationCaseConstraintsWorkflowAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='moderation_case'"))
                .containsExactly("moderation_case");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='moderation_case'"))
                .contains(
                        "moderation_case_pkey",
                        "fk_moderation_case_primary_report",
                        "fk_moderation_case_assignee",
                        "uq_moderation_case_primary_report",
                        "ck_moderation_case_state",
                        "ck_moderation_case_priority",
                        "ck_moderation_case_version",
                        "ck_moderation_case_due_time",
                        "ck_moderation_case_closed_state");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='moderation_case'"))
                .contains(
                        "moderation_case_pkey",
                        "uq_moderation_case_primary_report",
                        "idx_moderation_case_state_priority_due",
                        "idx_moderation_case_assignee_state");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='moderation_case'"))
                .contains("trg_moderation_case_workflow");
    }

    @Test
    void moderationActionConstraintsTriggersAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='moderation_action'"))
                .containsExactly("moderation_action");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='moderation_action'"))
                .contains(
                        "moderation_action_pkey",
                        "fk_moderation_action_case",
                        "fk_moderation_action_target",
                        "fk_moderation_action_actor",
                        "ck_moderation_action_type",
                        "ck_moderation_action_reason",
                        "ck_moderation_action_time");
        assertThat(queryNames("SELECT indexname FROM pg_indexes "
                        + "WHERE schemaname='minduel' AND tablename='moderation_action'"))
                .contains(
                        "moderation_action_pkey", "idx_moderation_action_case_created",
                        "idx_moderation_action_target_starts", "idx_moderation_action_type_starts");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='moderation_action'"))
                .contains("trg_moderation_action_immutable");
    }

    @Test
    void appealConstraintsReviewerSeparationAndIndexesExist() throws Exception {
        assertThat(queryNames("SELECT table_name FROM information_schema.tables "
                        + "WHERE table_schema='minduel' AND table_name='appeal'"))
                .containsExactly("appeal");
        assertThat(queryNames("SELECT conname FROM pg_constraint c JOIN pg_class t ON t.oid=c.conrelid "
                        + "JOIN pg_namespace n ON n.oid=t.relnamespace "
                        + "WHERE n.nspname='minduel' AND t.relname='appeal'"))
                .contains(
                        "appeal_pkey",
                        "fk_appeal_moderation_action",
                        "fk_appeal_appellant",
                        "fk_appeal_reviewer",
                        "ck_appeal_statement_present",
                        "ck_appeal_state",
                        "ck_appeal_decision",
                        "ck_appeal_decided_state");
        assertThat(queryNames(
                        "SELECT indexname FROM pg_indexes " + "WHERE schemaname='minduel' AND tablename='appeal'"))
                .contains(
                        "appeal_pkey", "idx_appeal_action_submitted",
                        "idx_appeal_appellant_submitted", "idx_appeal_state_submitted");
        assertThat(queryNames("SELECT trigger_name FROM information_schema.triggers "
                        + "WHERE event_object_schema='minduel' AND event_object_table='appeal'"))
                .contains("trg_appeal_reviewer_separation");
    }

    @Test
    void accountStatusConstraintRejectsUnknownValues() throws Exception {
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement()) {
            assertThatThrownBySql(() -> statement.execute(
                    "INSERT INTO minduel.account (id, status) VALUES (gen_random_uuid(), 'UNKNOWN')"));
        }
    }

    private static Set<String> queryNames(String sql) throws Exception {
        try (Connection connection = postgres.createConnection("");
                Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            var values = new java.util.HashSet<String>();
            while (result.next()) {
                values.add(result.getString(1));
            }
            return values;
        }
    }

    private static void assertThatThrownBySql(SqlOperation operation) {
        org.assertj.core.api.Assertions.assertThatThrownBy(operation::run).isInstanceOf(java.sql.SQLException.class);
    }

    private static Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null && !Files.exists(current.resolve("infrastructure/postgres/roles.sql"))) {
            current = current.getParent();
        }
        if (current == null) {
            throw new IllegalStateException("Cannot locate repository root");
        }
        return current;
    }

    @FunctionalInterface
    private interface SqlOperation {
        void run() throws Exception;
    }
}
