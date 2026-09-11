-- Data classification catalogue for every durable Minduel table.
-- Format: data_class | owner | purpose | retention_category
-- Classifications support privacy ops, support tooling and audit discovery.

DO $comments$
DECLARE
    rec record;
BEGIN
    FOR rec IN
        SELECT *
          FROM (VALUES
            ('account', 'identity', 'backend-identity', 'Private account lifecycle and status', 'account_lifecycle'),
            ('identity_provider', 'identity', 'backend-identity', 'External subject binding for authentication', 'account_lifecycle'),
            ('device', 'identity', 'backend-identity', 'Device registration and risk state', 'account_lifecycle'),
            ('session', 'identity', 'backend-identity', 'Authenticated session and refresh hashes', 'short_operational'),
            ('magic_link', 'identity', 'backend-identity', 'One-time email magic-link credentials', 'short_operational'),
            ('policy_document', 'consent', 'backend-consent', 'Versioned legal/policy artefacts', 'legal_policy'),
            ('policy_localisation', 'consent', 'backend-consent', 'Localised policy body hashes', 'legal_policy'),
            ('consent_record', 'consent', 'backend-consent', 'Immutable consent decisions', 'legal_policy'),
            ('adult_eligibility', 'consent', 'backend-consent', 'Adult eligibility verification outcome', 'account_lifecycle'),
            ('avatar', 'profile', 'backend-profile', 'Curated avatar assets', 'profile_content'),
            ('participant_profile', 'profile', 'backend-profile', 'Public pseudonymous profile fields', 'profile_content'),
            ('profile_setting', 'profile', 'backend-profile', 'Participant preference settings', 'profile_content'),
            ('content_boundary', 'profile', 'backend-profile', 'Content boundary selections', 'profile_content'),
            ('alias_history', 'profile', 'backend-profile', 'Restricted prior alias ciphertext history', 'restricted_history'),
            ('block_edge', 'profile', 'backend-profile', 'Participant block relationships', 'safety_enforcement'),
            ('affinity_dimension', 'assessment', 'backend-assessment', 'Affinity dimension catalogue', 'content_catalogue'),
            ('assessment_version', 'assessment', 'backend-assessment', 'Assessment content version metadata', 'content_catalogue'),
            ('assessment_item', 'assessment', 'backend-assessment', 'Binary assessment items', 'content_catalogue'),
            ('assessment_item_localisation', 'assessment', 'backend-assessment', 'Localised assessment wording', 'content_catalogue'),
            ('item_weight', 'assessment', 'backend-assessment', 'Item weight mapping into dimensions', 'content_catalogue'),
            ('consistency_pair', 'assessment', 'backend-assessment', 'Consistency pair definitions', 'content_catalogue'),
            ('assessment_progress', 'assessment', 'backend-assessment', 'In-progress assessment state', 'short_operational'),
            ('assessment_response', 'assessment', 'backend-assessment', 'Raw binary answers (restricted)', 'assessment_raw'),
            ('affinity_vector', 'assessment', 'backend-assessment', 'Derived 32-D affinity vector', 'affinity_vector'),
            ('competition', 'catalogue', 'backend-catalogue', 'Competition catalogue identity', 'content_catalogue'),
            ('competition_version', 'catalogue', 'backend-catalogue', 'Competition version metadata', 'content_catalogue'),
            ('competition_localisation', 'catalogue', 'backend-catalogue', 'Competition localisations', 'content_catalogue'),
            ('competition_vector', 'catalogue', 'backend-catalogue', 'Competition affinity targets', 'content_catalogue'),
            ('question', 'catalogue', 'backend-catalogue', 'Question catalogue identity', 'content_catalogue'),
            ('question_version', 'catalogue', 'backend-catalogue', 'Question version metadata', 'content_catalogue'),
            ('question_localisation', 'catalogue', 'backend-catalogue', 'Question localisations', 'content_catalogue'),
            ('question_affinity_target', 'catalogue', 'backend-catalogue', 'Question affinity targets', 'content_catalogue'),
            ('competition_question', 'catalogue', 'backend-catalogue', 'Competition-question membership', 'content_catalogue'),
            ('question_exposure', 'catalogue', 'backend-catalogue', 'Recent question exposure tracking', 'short_operational'),
            ('match_reservation', 'matchmaking', 'backend-matchmaking', 'Atomic match reservation records', 'match_battle'),
            ('battle', 'battle', 'backend-battle', 'Server-authoritative battle session', 'match_battle'),
            ('battle_participant', 'battle', 'backend-battle', 'Battle seats and public snapshots', 'match_battle'),
            ('battle_round', 'battle', 'backend-battle', 'Per-round question and timing state', 'match_battle'),
            ('answer_turn', 'battle', 'backend-battle', 'Answer turn timing metadata without audio', 'match_battle'),
            ('peer_score', 'battle', 'backend-battle', 'Opponent peer scores 0-10', 'match_battle'),
            ('fairness_response', 'battle', 'backend-battle', 'Fair/Unfair responses and strike generation', 'match_battle'),
            ('battle_state_event', 'battle', 'backend-battle', 'Append-only redacted battle events', 'match_battle'),
            ('battle_result', 'battle', 'backend-battle', 'Immutable battle result and totals', 'match_battle'),
            ('participant_progression', 'progression', 'backend-progression', 'Lifetime experience and title state', 'progression'),
            ('experience_award', 'progression', 'backend-progression', 'Winner experience award ledger', 'progression'),
            ('progression_integrity_action', 'progression', 'backend-progression', 'Integrity holds and awards freezes', 'progression'),
            ('report', 'safety', 'backend-safety', 'Safety reports with encrypted notes', 'safety_enforcement'),
            ('moderation_case', 'safety', 'backend-safety', 'Moderation case workflow state', 'safety_enforcement'),
            ('moderation_action', 'safety', 'backend-safety', 'Immutable moderation actions', 'safety_enforcement'),
            ('appeal', 'safety', 'backend-safety', 'Appeals with encrypted statements', 'safety_enforcement'),
            ('pair_exclusion', 'safety', 'backend-safety', 'Canonical severe pair exclusions', 'safety_enforcement'),
            ('push_token', 'notification', 'backend-notification', 'Encrypted push credentials', 'notification'),
            ('notification_preference', 'notification', 'backend-notification', 'Channel notification preferences', 'notification'),
            ('notification_delivery', 'notification', 'backend-notification', 'Delivery ledger without payload body', 'notification'),
            ('privacy_request', 'privacy', 'backend-privacy', 'Export and deletion request workflow', 'privacy_rights'),
            ('privacy_request_transition_audit', 'privacy', 'backend-privacy', 'Privacy request status transition audit', 'privacy_rights'),
            ('deletion_tombstone', 'privacy', 'backend-privacy', 'Hashed irreversible deletion tombstones', 'privacy_rights'),
            ('processor_operation', 'privacy', 'backend-privacy', 'Processor deletion/export confirmations', 'privacy_rights'),
            ('legal_hold', 'privacy', 'backend-privacy', 'Scoped and expiring legal preservation holds', 'legal_hold'),
            ('legal_hold_audit', 'privacy', 'backend-privacy', 'Append-only legal hold decisions and reviews', 'legal_hold'),
            ('audit_event', 'audit', 'backend-audit', 'Privileged append-only audit trail', 'audit_security'),
            ('outbox_event', 'audit', 'backend-audit', 'Transactional outbox with redacted payloads', 'short_operational'),
            ('feature_flag', 'administration', 'backend-administration', 'Environment feature flags', 'operational_config'),
            ('feature_flag_audit', 'administration', 'backend-administration', 'Feature flag change audit', 'operational_config'),
            ('runtime_configuration', 'administration', 'backend-administration', 'Typed runtime configuration', 'operational_config'),
            ('analytics_event', 'analytics', 'backend-analytics', 'Minimised product analytics events', 'analytics_minimised')
          ) AS t(table_name, data_class, owner_team, purpose, retention_category)
    LOOP
        IF EXISTS (
            SELECT 1
              FROM information_schema.tables
             WHERE table_schema = 'minduel'
               AND table_name = rec.table_name
               AND table_type = 'BASE TABLE'
        ) THEN
            EXECUTE format(
                'COMMENT ON TABLE minduel.%I IS %L',
                rec.table_name,
                format(
                    'data_class=%s; owner=%s; purpose=%s; retention_category=%s',
                    rec.data_class,
                    rec.owner_team,
                    rec.purpose,
                    rec.retention_category
                )
            );
        END IF;
    END LOOP;
END;
$comments$;

-- Sensitive column-level classifications (representative restricted fields).
COMMENT ON COLUMN minduel.assessment_response.answer IS
    'data_class=assessment; owner=backend-assessment; purpose=raw binary answer; retention_category=assessment_raw; access=restricted';
COMMENT ON COLUMN minduel.affinity_vector.values IS
    'data_class=assessment; owner=backend-assessment; purpose=derived vector values; retention_category=affinity_vector; access=restricted';
COMMENT ON COLUMN minduel.report.note_ciphertext IS
    'data_class=safety; owner=backend-safety; purpose=encrypted report note; retention_category=safety_enforcement; access=restricted';
COMMENT ON COLUMN minduel.appeal.statement_ciphertext IS
    'data_class=safety; owner=backend-safety; purpose=encrypted appeal statement; retention_category=safety_enforcement; access=restricted';
COMMENT ON COLUMN minduel.push_token.token_ciphertext IS
    'data_class=notification; owner=backend-notification; purpose=encrypted push token; retention_category=notification; access=restricted; never_log=true';
COMMENT ON COLUMN minduel.deletion_tombstone.account_hash IS
    'data_class=privacy; owner=backend-privacy; purpose=one-way account hash; retention_category=privacy_rights; access=restricted';
COMMENT ON COLUMN minduel.analytics_event.payload_json IS
    'data_class=analytics; owner=backend-analytics; purpose=bounded redacted analytics payload; retention_category=analytics_minimised; no_raw_vectors_answers_notes=true';
COMMENT ON COLUMN minduel.audit_event.metadata IS
    'data_class=audit; owner=backend-audit; purpose=append-only audit metadata object; retention_category=audit_security; access=restricted';
