-- Deterministic, synthetic, local-only data for broad API and Management SPA testing.
-- This seed is idempotent and must never be applied outside the local stack.
BEGIN;

-- An all-capabilities synthetic administrator. Authentication still requires a
-- signed assertion from the ignored local provider key.
INSERT INTO minduel.account (id, status, created_at, updated_at)
VALUES ('00000000-0000-4000-8000-000000000099', 'ACTIVE', '2026-07-01T00:00:00Z', '2026-07-01T00:00:00Z')
ON CONFLICT (id) DO UPDATE SET status = 'ACTIVE', updated_at = EXCLUDED.updated_at;

INSERT INTO minduel.local_admin_identity (id, issuer, subject, display_name, active, created_at)
VALUES (
  '00000000-0000-4000-8000-000000000099',
  'https://auth.minduel.local/admin',
  'local-test-admin-all-features',
  'Local Test Administrator - All Features',
  true,
  '2026-07-01T00:00:00Z'
)
ON CONFLICT (issuer, subject) DO UPDATE SET display_name = EXCLUDED.display_name, active = true;

INSERT INTO minduel.local_admin_role (admin_identity_id, role)
SELECT '00000000-0000-4000-8000-000000000099'::uuid, role
FROM (VALUES
  ('CONTENT_EDITOR'), ('CONTENT_REVIEWER'), ('MODERATOR'), ('TRUST_SAFETY_LEAD'),
  ('PRIVACY_OPERATOR'), ('SUPPORT_AGENT'), ('SYSTEM_ADMINISTRATOR'), ('SECURITY_AUDITOR')
) AS roles(role)
ON CONFLICT DO NOTHING;

-- Identity and profile-adjacent history for the two playable participants.
INSERT INTO minduel.alias_history (id, account_id, alias_ciphertext, alias_lookup_hash, changed_at, reason)
SELECT md5('test-alias-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       convert_to('synthetic-alias-' || g, 'UTF8'), digest('synthetic-alias-' || g, 'sha256'),
       '2026-07-01T01:00:00Z'::timestamptz + g * interval '1 hour', 'LOCAL_TEST_CHANGE'
FROM generate_series(1, 8) AS g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.content_boundary (id, account_id, boundary_code, excluded, updated_at)
SELECT md5('test-boundary-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       'TEST_BOUNDARY_' || g, g % 3 = 0, '2026-07-01T02:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 8) AS g
ON CONFLICT (account_id, boundary_code) DO NOTHING;

INSERT INTO minduel.block_edge (id, blocker_account_id, blocked_account_id, context_type, context_id, created_at, removed_at)
SELECT md5('test-block-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000102'::uuid ELSE '00000000-0000-4000-8000-000000000101'::uuid END,
       (ARRAY['BATTLE','REPORT','HISTORY'])[((g - 1) % 3) + 1],
       CASE WHEN g <= 4 THEN (SELECT id FROM minduel.battle ORDER BY id LIMIT 1) ELSE NULL END,
       '2026-07-02T00:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g > 2 THEN '2026-07-03T00:00:00Z'::timestamptz + g * interval '1 hour' ELSE NULL END
FROM generate_series(1, 8) AS g
ON CONFLICT (id) DO NOTHING;

-- Participant sessions, push registrations, preferences, and magic-link states.
INSERT INTO minduel.session (
  id, account_id, device_id, token_family_id, refresh_token_hash, previous_hash,
  issued_at, expires_at, rotated_at, revoked_at, reuse_detected_at
)
SELECT md5('test-session-' || g)::uuid, d.account_id, d.id,
       md5('test-token-family-' || g)::uuid, digest('refresh-' || g, 'sha256'),
       CASE WHEN g > 2 THEN digest('previous-' || g, 'sha256') END,
       '2026-07-03T00:00:00Z'::timestamptz + g * interval '1 hour',
       '2026-08-03T00:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g > 2 THEN '2026-07-04T00:00:00Z'::timestamptz + g * interval '1 hour' END,
       CASE WHEN g IN (5,6) THEN '2026-07-05T00:00:00Z'::timestamptz + g * interval '1 hour' END,
       CASE WHEN g = 6 THEN '2026-07-06T00:00:00Z'::timestamptz END
FROM generate_series(1, 6) AS g
CROSS JOIN LATERAL (
  SELECT id, account_id FROM minduel.device ORDER BY id OFFSET ((g - 1) % 2) LIMIT 1
) AS d
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.magic_link (
  id, email_lookup_hash, email_ciphertext, token_hash, requested_at, expires_at,
  redeemed_at, request_ip_hash, language
)
SELECT md5('test-magic-link-' || g)::uuid, digest('email-' || g, 'sha256'),
       convert_to('test' || g || '@example.invalid', 'UTF8'), digest('magic-token-' || g, 'sha256'),
       '2026-07-04T00:00:00Z'::timestamptz + g * interval '10 minutes',
       '2026-07-04T01:00:00Z'::timestamptz + g * interval '10 minutes',
       CASE WHEN g % 3 = 0 THEN '2026-07-04T00:30:00Z'::timestamptz + g * interval '10 minutes' END,
       digest('192.0.2.' || g, 'sha256'), CASE WHEN g % 2 = 0 THEN 'ar'::char(2) ELSE 'en'::char(2) END
FROM generate_series(1, 10) AS g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.push_token (
  id, account_id, device_id, provider, token_ciphertext, token_lookup_hash,
  app_version, created_at, last_used_at, invalidated_at
)
SELECT md5('test-push-' || g)::uuid, d.account_id, d.id, 'FCM',
       convert_to('synthetic-fcm-' || g, 'UTF8'), digest('synthetic-fcm-' || g, 'sha256'),
       '0.1.0-local', '2026-07-05T00:00:00Z'::timestamptz + g * interval '1 hour',
       '2026-07-06T00:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g IN (5,6) THEN '2026-07-07T00:00:00Z'::timestamptz + g * interval '1 hour' END
FROM generate_series(1, 6) AS g
CROSS JOIN LATERAL (
  SELECT id, account_id FROM minduel.device ORDER BY id OFFSET ((g - 1) % 2) LIMIT 1
) AS d
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.notification_preference (
  account_id, match_enabled, security_enabled, moderation_enabled, operations_enabled,
  marketing_enabled, version, updated_at
)
SELECT id, true, true, g % 2 = 0, g % 3 <> 0, g % 4 = 0, g,
       '2026-07-07T00:00:00Z'::timestamptz + g * interval '1 minute'
FROM (SELECT id, row_number() OVER (ORDER BY id)::int AS g FROM minduel.account ORDER BY id LIMIT 10) a
ON CONFLICT (account_id) DO NOTHING;

-- Assessment-response retention coverage is cardinality-limited to one job per vector.
INSERT INTO minduel.assessment_response_purge_job (
  vector_id, account_id, assessment_version_id, vector_created_at, purge_at, completed_at
)
SELECT id, account_id, assessment_version_id, created_at, created_at + interval '30 days',
       CASE WHEN row_number() OVER (ORDER BY id) = 1 THEN created_at + interval '31 days' END
FROM minduel.affinity_vector
ON CONFLICT (vector_id) DO NOTHING;

-- Durable battle runtime, media, and event history for the seeded completed battle.
INSERT INTO minduel.battle_aggregate_snapshot (battle_id, state_json, optimistic_version, updated_at)
SELECT id, jsonb_build_object('state', state, 'round', current_round, 'synthetic', true), version,
       COALESCE(completed_at, created_at)
FROM minduel.battle
ON CONFLICT (battle_id) DO NOTHING;

INSERT INTO minduel.battle_command_idempotency (principal_account_id, client_command_id, result_token, accepted_at)
SELECT CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       md5('test-command-' || g)::uuid, 'accepted:test-command-' || g,
       '2026-07-08T00:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 12) AS g
ON CONFLICT DO NOTHING;

INSERT INTO minduel.battle_deadline (
  id, battle_id, timeout_kind, round_number, fire_at, idempotency_key, cancelled, enqueued_at, created_at
)
SELECT md5('test-deadline-' || g)::uuid, b.id,
       (ARRAY['MATCH_ACCEPTANCE','MEDIA_CONNECTION','ANSWER','SCORE','FAIRNESS','DISCUSSION','READINESS','DISCONNECT'])[((g - 1) % 8) + 1],
       LEAST(g, 10), '2026-07-08T01:00:00Z'::timestamptz + g * interval '1 minute',
       'test-deadline-' || g, g % 4 = 0,
       CASE WHEN g % 3 = 0 THEN '2026-07-08T01:05:00Z'::timestamptz + g * interval '1 minute' END,
       '2026-07-08T00:00:00Z'::timestamptz
FROM generate_series(1, 10) AS g CROSS JOIN (SELECT id FROM minduel.battle ORDER BY id LIMIT 1) b
ON CONFLICT DO NOTHING;

INSERT INTO minduel.battle_timeout_command (
  command_id, battle_id, timeout_kind, round_number, idempotency_key, due_at, enqueued_at, processed_at
)
SELECT md5('test-timeout-' || g)::uuid, b.id,
       (ARRAY['ANSWER','SCORE','FAIRNESS','DISCUSSION','DISCONNECT'])[((g - 1) % 5) + 1],
       g, 'test-timeout-' || g,
       '2026-07-08T02:00:00Z'::timestamptz + g * interval '1 minute',
       '2026-07-08T02:01:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g <= 3 THEN '2026-07-08T02:02:00Z'::timestamptz + g * interval '1 minute' END
FROM generate_series(1, 8) AS g CROSS JOIN (SELECT id FROM minduel.battle ORDER BY id LIMIT 1) b
ON CONFLICT DO NOTHING;

INSERT INTO minduel.battle_state_event (id, battle_id, sequence, event_type, payload_json, occurred_at, correlation_id)
SELECT md5('test-battle-event-' || g)::uuid, b.id, 100 + g,
       (ARRAY['STATE_SNAPSHOT','ROUND_STARTED','SCORES_REVEALED','ROUND_COMPLETED'])[((g - 1) % 4) + 1],
       jsonb_build_object('round', ((g - 1) % 10) + 1, 'synthetic', true),
       '2026-07-08T03:00:00Z'::timestamptz + g * interval '1 minute', md5('test-correlation-' || g)::uuid
FROM generate_series(1, 20) AS g CROSS JOIN (SELECT id FROM minduel.battle ORDER BY id LIMIT 1) b
ON CONFLICT DO NOTHING;

INSERT INTO minduel.media_room_binding (battle_id, room_name, created_at, closed_at)
SELECT id, 'mr_' || replace(id::text, '-', ''), created_at, completed_at
FROM minduel.battle
ON CONFLICT (battle_id) DO NOTHING;

INSERT INTO minduel.media_participant_binding (battle_id, account_id, seat, participant_identity, created_at, revoked_at)
SELECT battle_id, account_id, seat, 'mp_' || md5(battle_id::text || ':' || account_id::text),
       '2026-07-08T04:00:00Z', '2026-07-08T05:00:00Z'
FROM minduel.battle_participant
ON CONFLICT (battle_id, account_id) DO NOTHING;

INSERT INTO minduel.question_exposure (id, account_id, question_version_id, battle_id, exposed_at)
SELECT md5('test-exposure-' || p.account_id || '-' || q.id)::uuid, p.account_id, q.id, b.id,
       '2026-07-08T06:00:00Z'::timestamptz + q.ordinal * interval '1 minute'
FROM (SELECT account_id FROM minduel.battle_participant LIMIT 2) p
CROSS JOIN (SELECT id, row_number() OVER (ORDER BY id) AS ordinal FROM minduel.question_version ORDER BY id LIMIT 10) q
CROSS JOIN (SELECT id FROM minduel.battle ORDER BY id LIMIT 1) b
ON CONFLICT DO NOTHING;

INSERT INTO minduel.recommendation_audit (
  id, match_id, account_a_id, account_b_id, language, option_competition_version_ids,
  score_components, algorithm_version, selection_version, selected_competition_version_id,
  neutral_fallback_used, created_at, selected_at
)
SELECT md5('test-recommendation-' || g)::uuid, m.id, m.account_a_id, m.account_b_id, m.language,
       ARRAY(SELECT id FROM minduel.competition_version ORDER BY id LIMIT 4),
       jsonb_build_object('affinity', 0.50 + g * 0.01, 'waitFairness', 0.8, 'synthetic', true),
       'test-recommendation-v1', 'test-selection-v1', m.competition_version_id, g % 5 = 0,
       '2026-07-08T07:00:00Z'::timestamptz + g * interval '1 minute',
       '2026-07-08T07:01:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 8) g CROSS JOIN (SELECT * FROM minduel.match_reservation ORDER BY id LIMIT 1) m
ON CONFLICT (id) DO NOTHING;

-- Progression and integrity review states.
INSERT INTO minduel.participant_progression (account_id, total_experience, title_index, version, updated_at)
VALUES
  ('00000000-0000-4000-8000-000000000101', 0.75, 0, 1, '2026-07-09T00:00:00Z'),
  ('00000000-0000-4000-8000-000000000102', 0.00, 0, 1, '2026-07-09T00:00:00Z')
ON CONFLICT (account_id) DO NOTHING;

INSERT INTO minduel.experience_award (
  id, battle_id, account_id, amount, previous_total, new_total, status, rule_version, created_at, applied_at
)
SELECT md5('test-award-' || p.battle_id || ':' || p.account_id)::uuid, p.battle_id, p.account_id,
       CASE WHEN p.seat = 'A' THEN 0.75 ELSE 0.00 END, 0,
       CASE WHEN p.seat = 'A' THEN 0.75 ELSE 0.00 END,
       CASE WHEN p.seat = 'A' THEN 'APPLIED' ELSE 'HELD' END,
       'local-progression-v1', '2026-07-09T00:01:00Z',
       CASE WHEN p.seat = 'A' THEN '2026-07-09T00:02:00Z'::timestamptz END
FROM minduel.battle_participant p
ON CONFLICT (battle_id, account_id) DO NOTHING;

INSERT INTO minduel.progression_integrity_action (
  id, experience_award_id, action, reason_code, requested_by, approved_by, created_at
)
SELECT md5('test-integrity-' || g)::uuid, a.id,
       (ARRAY['HOLD','RELEASE','REVERSAL'])[((g - 1) % 3) + 1],
       'SYNTHETIC_REVIEW_' || g, '00000000-0000-4000-8000-000000000099', NULL,
       '2026-07-09T01:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 6) g CROSS JOIN (SELECT id FROM minduel.experience_award ORDER BY id LIMIT 1) a
ON CONFLICT (id) DO NOTHING;

-- Safety, moderation, action, appeal, evidence, and pair-exclusion lifecycles.
INSERT INTO minduel.report (
  id, reporter_account_id, target_account_id, battle_id, reason_code, note_ciphertext, severity, status, created_at
)
SELECT md5('test-report-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000102'::uuid ELSE '00000000-0000-4000-8000-000000000101'::uuid END,
       b.id, 'SYNTHETIC_REASON_' || g, convert_to('Synthetic encrypted note ' || g, 'UTF8'),
       (ARRAY['LOW','MEDIUM','HIGH','CRITICAL'])[((g - 1) % 4) + 1],
       (ARRAY['SUBMITTED','TRIAGED','INVESTIGATING','RESOLVED','DISMISSED'])[((g - 1) % 5) + 1],
       '2026-07-10T00:00:00Z'::timestamptz + g * interval '1 hour'
FROM generate_series(1, 10) g CROSS JOIN (SELECT id FROM minduel.battle ORDER BY id LIMIT 1) b
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.moderation_case (
  id, primary_report_id, assigned_to, state, priority, version, opened_at, due_at, closed_at
)
SELECT md5('test-case-' || g)::uuid, md5('test-report-' || g)::uuid,
       '00000000-0000-4000-8000-000000000099',
       CASE WHEN g = 10 THEN 'CLOSED' ELSE (ARRAY['OPEN','TRIAGED','IN_REVIEW','ACTIONED','APPEALED'])[((g - 1) % 5) + 1] END,
       (ARRAY['LOW','MEDIUM','HIGH','CRITICAL'])[((g - 1) % 4) + 1], g,
       '2026-07-10T01:00:00Z'::timestamptz + g * interval '1 hour',
       '2026-07-12T01:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g = 10 THEN '2026-07-11T01:00:00Z'::timestamptz + g * interval '1 hour' END
FROM generate_series(1, 10) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.moderation_action (
  id, case_id, target_account_id, action_type, reason_code, starts_at, ends_at, actor_id, created_at
)
SELECT md5('test-action-' || g)::uuid, md5('test-case-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000102'::uuid ELSE '00000000-0000-4000-8000-000000000101'::uuid END,
       (ARRAY['INFORMATION','WARNING','RESTRICTION','SUSPENSION','PERMANENT_BAN'])[((g - 1) % 5) + 1],
       'SYNTHETIC_ACTION_' || g, '2026-07-11T00:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g % 5 IN (2,3,4) THEN '2026-07-20T00:00:00Z'::timestamptz + g * interval '1 hour' END,
       '00000000-0000-4000-8000-000000000099', '2026-07-11T00:00:00Z'::timestamptz + g * interval '1 hour'
FROM generate_series(1, 10) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.appeal (
  id, moderation_action_id, appellant_account_id, statement_ciphertext, state,
  reviewer_id, submitted_at, decided_at, decision, decision_reason, version
)
SELECT md5('test-appeal-' || g)::uuid, md5('test-action-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000102'::uuid ELSE '00000000-0000-4000-8000-000000000101'::uuid END,
       convert_to('Synthetic appeal statement ' || g, 'UTF8'),
       CASE WHEN g <= 3 THEN (ARRAY['SUBMITTED','ELIGIBILITY_REVIEW','IN_REVIEW'])[g]
            ELSE (ARRAY['UPHELD','MODIFIED','OVERTURNED'])[((g - 4) % 3) + 1] END,
       CASE WHEN g > 3 THEN '00000000-0000-4000-8000-000000000002'::uuid END,
       '2026-07-12T00:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g > 3 THEN '2026-07-13T00:00:00Z'::timestamptz + g * interval '1 hour' END,
       CASE WHEN g > 3 THEN (ARRAY['UPHOLD','MODIFY','OVERTURN'])[((g - 4) % 3) + 1] END,
       CASE WHEN g > 3 THEN 'Synthetic reviewed decision ' || g END, g
FROM generate_series(1, 10) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.moderation_evidence_metadata (
  id, case_id, evidence_type, source_object_type, source_object_id, metadata, purpose, collected_by, created_at
)
SELECT md5('test-evidence-' || g)::uuid, md5('test-case-' || g)::uuid,
       (ARRAY['REPORT_METADATA','BATTLE_METADATA','ACCOUNT_HISTORY'])[((g - 1) % 3) + 1],
       'REPORT', md5('test-report-' || g)::uuid,
       jsonb_build_object('synthetic', true, 'sequence', g), 'LOCAL_MODERATION_TEST',
       '00000000-0000-4000-8000-000000000099', '2026-07-12T02:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 10) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.moderation_finding (id, case_id, finding_code, determination, summary, actor_id, created_at)
SELECT md5('test-finding-' || g)::uuid, md5('test-case-' || g)::uuid,
       'SYNTHETIC_FINDING_' || g,
       (ARRAY['SUBSTANTIATED','UNSUBSTANTIATED','INCONCLUSIVE'])[((g - 1) % 3) + 1],
       'Synthetic finding summary for workflow testing ' || g,
       '00000000-0000-4000-8000-000000000099', '2026-07-12T03:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 10) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.moderation_case_link (case_id, linked_case_id, relation, reason, linked_by, created_at)
SELECT md5('test-case-' || g)::uuid, md5('test-case-' || (g + 1))::uuid,
       'RELATED_ACCOUNT', 'Synthetic related-case chain ' || g,
       '00000000-0000-4000-8000-000000000099', '2026-07-12T04:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 9) g
ON CONFLICT DO NOTHING;

INSERT INTO minduel.pair_exclusion (id, account_low, account_high, source_case_id, active, created_at, expires_at)
SELECT md5('test-pair-exclusion-' || g)::uuid,
       LEAST('00000000-0000-4000-8000-000000000101'::uuid, '00000000-0000-4000-8000-000000000102'::uuid),
       GREATEST('00000000-0000-4000-8000-000000000101'::uuid, '00000000-0000-4000-8000-000000000102'::uuid),
       md5('test-case-' || g)::uuid, g = 1,
       '2026-07-12T05:00:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g % 2 = 0 THEN '2027-01-01T00:00:00Z'::timestamptz END
FROM generate_series(1, 10) g
ON CONFLICT (id) DO NOTHING;

-- Privacy operations and legal-hold review histories.
INSERT INTO minduel.privacy_request (
  id, account_id, type, status, requested_at, due_at, completed_at,
  export_object_key, expires_at, retained_scope, version,
  identity_verification_status, identity_verification_method, identity_verified_at, identity_verified_by
)
SELECT md5('test-privacy-request-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       CASE WHEN g <= 6 THEN 'EXPORT' ELSE 'DELETION' END,
       (ARRAY['REQUESTED','PROCESSING','READY','EXPIRED','FAILED','COMPLETED',
              'REQUESTED','RESTRICTED','COMPLETED','RECOVERED','FAILED','COMPLETED'])[g],
       '2026-07-13T00:00:00Z'::timestamptz + g * interval '1 hour',
       '2026-08-13T00:00:00Z'::timestamptz + g * interval '1 hour',
       CASE WHEN g IN (3,4,5,6,9,10,11,12) THEN '2026-07-14T00:00:00Z'::timestamptz + g * interval '1 hour' END,
       CASE WHEN g IN (3,6) THEN 'synthetic/privacy/export-' || g || '.json' END,
       CASE WHEN g IN (3,4,6) THEN '2026-08-14T00:00:00Z'::timestamptz + g * interval '1 hour' END,
       CASE WHEN g >= 7 THEN jsonb_build_array('minimal-deletion-tombstone') ELSE '[]'::jsonb END,
       g, 'NOT_STARTED', NULL, NULL, NULL
FROM generate_series(1, 12) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.legal_hold (
  id, scope, authority_ref, starts_at, expires_at, next_review_at, status, created_by, created_at, version
)
SELECT md5('test-legal-hold-' || g)::uuid,
       ARRAY['account:00000000-0000-4000-8000-00000000010' || CASE WHEN g % 2 = 1 THEN '1' ELSE '2' END, 'case:' || md5('test-case-' || g)::uuid::text],
       'LOCAL-AUTHORITY-' || g, '2026-07-13T00:00:00Z'::timestamptz + g * interval '1 day',
       '2026-12-13T00:00:00Z'::timestamptz + g * interval '1 day',
       '2026-08-13T00:00:00Z'::timestamptz + g * interval '1 day',
       (ARRAY['ACTIVE','RELEASED','EXPIRED'])[((g - 1) % 3) + 1],
       '00000000-0000-4000-8000-000000000099', '2026-07-13T00:00:00Z', g
FROM generate_series(1, 8) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.legal_hold_audit (id, legal_hold_id, action, actor_id, occurred_at, reason_ref)
SELECT md5('test-legal-hold-audit-' || g)::uuid, md5('test-legal-hold-' || (((g - 1) % 8) + 1))::uuid,
       (ARRAY['CREATED','REVIEWED','SCOPE_CHANGED','RELEASED','EXPIRED'])[((g - 1) % 5) + 1],
       '00000000-0000-4000-8000-000000000099', '2026-07-14T00:00:00Z'::timestamptz + g * interval '1 hour',
       'LOCAL-HOLD-REVIEW-' || g
FROM generate_series(1, 12) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.processor_operation (
  id, privacy_request_id, processor_key, operation, status, requested_at,
  completed_at, evidence_ref, version
)
SELECT md5('test-processor-operation-' || g)::uuid, p.id,
       'synthetic-processor-' || g,
       (ARRAY['DELETE','EXPORT','ANONYMISE','CONFIRM'])[((g - 1) % 4) + 1],
       (ARRAY['REQUESTED','PROCESSING','COMPLETED','FAILED'])[((g - 1) % 4) + 1],
       '2026-07-14T02:00:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g % 4 IN (3,0) THEN '2026-07-14T03:00:00Z'::timestamptz + g * interval '1 minute' END,
       CASE WHEN g % 4 IN (3,0) THEN 'synthetic-evidence/processor-' || g END, g
FROM generate_series(1, 12) g CROSS JOIN (SELECT id FROM minduel.privacy_request ORDER BY id LIMIT 1) p
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.privacy_request_exception (
  id, privacy_request_id, exception_type, status, reason, created_by, created_at,
  resolved_by, resolved_at, resolution_reason, version
)
SELECT md5('test-privacy-exception-' || g)::uuid, p.id,
       (ARRAY['LEGAL_HOLD','IDENTITY_VERIFICATION','PROCESSOR_FAILURE','STATUTORY_EXCEPTION','MANUAL_REVIEW'])[((g - 1) % 5) + 1],
       CASE WHEN g % 2 = 0 THEN 'RESOLVED' ELSE 'OPEN' END,
       'Synthetic privacy exception for workflow testing ' || g,
       '00000000-0000-4000-8000-000000000099',
       '2026-07-14T04:00:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g % 2 = 0 THEN '00000000-0000-4000-8000-000000000002'::uuid END,
       CASE WHEN g % 2 = 0 THEN '2026-07-14T05:00:00Z'::timestamptz + g * interval '1 minute' END,
       CASE WHEN g % 2 = 0 THEN 'Synthetic resolution ' || g END, g
FROM generate_series(1, 10) g CROSS JOIN (SELECT id FROM minduel.privacy_request ORDER BY id LIMIT 1) p
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.privacy_request_transition_audit (
  id, privacy_request_id, account_id, from_status, to_status, transitioned_at, version_after
)
SELECT md5('test-privacy-transition-' || g)::uuid, p.id, p.account_id,
       CASE WHEN g = 1 THEN NULL ELSE (ARRAY['REQUESTED','RESTRICTED','PROCESSING','READY','COMPLETED'])[((g - 2) % 5) + 1] END,
       (ARRAY['REQUESTED','RESTRICTED','PROCESSING','READY','COMPLETED'])[((g - 1) % 5) + 1],
       '2026-07-14T06:00:00Z'::timestamptz + g * interval '1 minute', g
FROM generate_series(1, 10) g CROSS JOIN (SELECT id, account_id FROM minduel.privacy_request ORDER BY id LIMIT 1) p
ON CONFLICT (id) DO NOTHING;

-- Configuration rows exercise enabled/disabled and typed-value states. Database
-- triggers create the corresponding immutable audit rows.
INSERT INTO minduel.feature_flag (id, key, value_json, version, environment, enabled, updated_by, updated_at)
SELECT md5('test-flag-' || g)::uuid, 'test.feature.' || g,
       jsonb_build_object('cohort', 'synthetic', 'rolloutPercent', g * 10), 0, 'LOCAL', g % 2 = 1,
       '00000000-0000-4000-8000-000000000099', '2026-07-15T00:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 10) g
ON CONFLICT (key, environment) DO NOTHING;

INSERT INTO minduel.runtime_configuration (
  id, key, value_json, schema_version, version, environment, updated_by, updated_at
)
SELECT md5('test-runtime-' || g)::uuid, 'test.runtime.' || g,
       jsonb_build_object('type', CASE WHEN g % 2 = 0 THEN 'integer' ELSE 'boolean' END,
                          'value', CASE WHEN g % 2 = 0 THEN to_jsonb(g * 10) ELSE to_jsonb(g % 3 = 0) END),
       1, 0, 'LOCAL', '00000000-0000-4000-8000-000000000099',
       '2026-07-15T01:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 10) g
ON CONFLICT (key, environment) DO NOTHING;

INSERT INTO minduel.release_evidence (
  id, release_key, evidence_type, title, status, source_ref, summary,
  evidence_version, collected_by, collected_at, correlation_id
)
SELECT md5('test-release-evidence-' || g)::uuid, 'LOCAL-TEST-RELEASE',
       'TEST_TYPE_' || g, 'Synthetic release evidence ' || g,
       (ARRAY['COLLECTED','PASSED','FAILED','WAIVED'])[((g - 1) % 4) + 1],
       'build/evidence/synthetic/' || g, 'Synthetic evidence record for Management SPA testing.',
       1, '00000000-0000-4000-8000-000000000099',
       '2026-07-15T02:00:00Z'::timestamptz + g * interval '1 minute', md5('test-evidence-correlation-' || g)::uuid
FROM generate_series(1, 12) g
ON CONFLICT (release_key, evidence_type, evidence_version) DO NOTHING;

-- Redacted analytics, audit partitions, outbox delivery states, and notification states.
INSERT INTO minduel.analytics_event (id, account_pseudonym, event_name, schema_version, payload_json, consent_class, occurred_at)
SELECT md5('test-analytics-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       'synthetic_test_event_' || g, 1, jsonb_build_object('synthetic', true, 'sequence', g),
       (ARRAY['ESSENTIAL','OPTIONAL','EXPERIMENT'])[((g - 1) % 3) + 1],
       '2026-07-16T00:00:00Z'::timestamptz + g * interval '1 minute'
FROM generate_series(1, 20) g
ON CONFLICT (id) DO NOTHING;

-- July rows route to the explicit monthly partition; August rows route to default.
INSERT INTO minduel.audit_event (
  id, actor_type, actor_id, action, object_type, object_id, purpose, outcome, correlation_id, metadata, occurred_at
)
SELECT md5('test-audit-july-' || g)::uuid, 'STAFF', '00000000-0000-4000-8000-000000000099',
       'SYNTHETIC_ACTION_' || g, 'SYNTHETIC_OBJECT', md5('test-audit-object-' || g)::uuid,
       'LOCAL_TESTING', CASE WHEN g % 4 = 0 THEN 'DENIED' ELSE 'SUCCESS' END,
       md5('test-audit-correlation-' || g)::uuid, jsonb_build_object('synthetic', true, 'sequence', g),
       '2026-07-16T01:00:00Z'::timestamptz + g * interval '1 hour'
FROM generate_series(1, 12) g
ON CONFLICT DO NOTHING;

INSERT INTO minduel.audit_event (
  id, actor_type, actor_id, action, object_type, object_id, purpose, outcome, correlation_id, metadata, occurred_at
)
SELECT md5('test-audit-default-' || g)::uuid, 'SYSTEM', NULL,
       'SYNTHETIC_JOB_' || g, 'LOCAL_JOB', md5('test-job-' || g)::uuid,
       'LOCAL_TESTING', 'SUCCESS', md5('test-default-correlation-' || g)::uuid,
       jsonb_build_object('synthetic', true, 'sequence', g),
       '2026-08-16T01:00:00Z'::timestamptz + g * interval '1 hour'
FROM generate_series(1, 12) g
ON CONFLICT DO NOTHING;

INSERT INTO minduel.outbox_event (
  id, aggregate_type, aggregate_id, event_type, payload_json, created_at, available_at,
  published_at, attempts, last_error_code, schema_version, claimed_until, dead_lettered_at
)
SELECT md5('test-outbox-' || g)::uuid, 'SYNTHETIC_AGGREGATE', md5('test-aggregate-' || g)::uuid,
       'SyntheticEvent' || g, jsonb_build_object('synthetic', true, 'sequence', g),
       '2026-07-17T00:00:00Z'::timestamptz + g * interval '1 minute',
       '2026-07-17T00:01:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g <= 6 THEN '2026-07-17T00:02:00Z'::timestamptz + g * interval '1 minute' END,
       CASE WHEN g <= 6 THEN 1 ELSE g - 6 END,
       CASE WHEN g IN (8,9,10) THEN 'SYNTHETIC_PROVIDER_ERROR' END, 1,
       CASE WHEN g = 7 THEN '2026-07-17T00:10:00Z'::timestamptz END,
       CASE WHEN g IN (11,12) THEN '2026-07-18T00:00:00Z'::timestamptz END
FROM generate_series(1, 12) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.notification_delivery (
  id, account_id, event_id, template_key, language, status, provider_message_id,
  attempts, created_at, delivered_at, next_attempt_at, claimed_until, last_error_code
)
SELECT md5('test-notification-' || g)::uuid,
       CASE WHEN g % 2 = 1 THEN '00000000-0000-4000-8000-000000000101'::uuid ELSE '00000000-0000-4000-8000-000000000102'::uuid END,
       md5('test-notification-event-' || g)::uuid, 'synthetic.template.' || g,
       CASE WHEN g % 2 = 0 THEN 'ar'::char(2) ELSE 'en'::char(2) END,
       (ARRAY['PENDING','SENT','DELIVERED','FAILED','SKIPPED','INVALID_TOKEN'])[((g - 1) % 6) + 1],
       CASE WHEN g % 6 IN (1,2,3) THEN 'synthetic-provider-' || g END,
       g % 4, '2026-07-18T00:00:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g % 6 = 3 THEN '2026-07-18T00:05:00Z'::timestamptz + g * interval '1 minute' END,
       '2026-07-18T00:10:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g % 6 = 1 THEN '2026-07-18T00:15:00Z'::timestamptz + g * interval '1 minute' END,
       CASE WHEN g % 6 IN (4,6) THEN 'SYNTHETIC_DELIVERY_ERROR' END
FROM generate_series(1, 18) g
ON CONFLICT (event_id, account_id) DO NOTHING;

-- Static asset catalogue and retention-run history.
INSERT INTO minduel.approved_static_asset (id, object_key, media_type, byte_size, sha256, approved_at, expires_at)
SELECT md5('test-asset-' || g)::uuid, 'synthetic/assets/test-' || g ||
       CASE WHEN g % 4 = 1 THEN '.png' WHEN g % 4 = 2 THEN '.webp' WHEN g % 4 = 3 THEN '.woff2' ELSE '.json' END,
       (ARRAY['image/png','image/webp','font/woff2','application/json'])[((g - 1) % 4) + 1],
       1024 * g, encode(digest('synthetic-asset-' || g, 'sha256'), 'hex'),
       '2026-07-19T00:00:00Z'::timestamptz + g * interval '1 minute',
       CASE WHEN g % 3 = 0 THEN '2027-07-19T00:00:00Z'::timestamptz END
FROM generate_series(1, 12) g
ON CONFLICT (object_key) DO NOTHING;

INSERT INTO minduel.local_retention_run (id, started_at, completed_at, counts)
SELECT md5('test-retention-' || g)::uuid,
       '2026-07-20T00:00:00Z'::timestamptz + g * interval '1 day',
       '2026-07-20T00:05:00Z'::timestamptz + g * interval '1 day',
       jsonb_build_object('synthetic', true, 'purgedResponses', g * 10, 'expiredSessions', g)
FROM generate_series(1, 8) g
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.local_seed_manifest (fixture_id, description, seed_version, seed_hash, applied_at)
VALUES (
  'minduel-comprehensive-test-data-v1',
  'Deterministic synthetic coverage for all local database domains and Management SPA workflows',
  'minduel-local-v2',
  '6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f',
  '2026-07-20T01:00:00Z'
)
ON CONFLICT (fixture_id) DO UPDATE SET description = EXCLUDED.description, seed_hash = EXCLUDED.seed_hash;

COMMIT;
