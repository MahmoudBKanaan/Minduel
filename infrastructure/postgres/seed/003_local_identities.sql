-- Synthetic identities use the same account/provider/device, consent, profile and
-- completed-assessment relations as newly registered participants. No UI bypass flag exists.
BEGIN;

WITH participants(account_id, language, alias, avatar_key, ordinal) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en', 'Local Cedar', 'profile_avatar_a01', 1),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar', 'ندى محلية', 'profile_avatar_a02', 2)
)
INSERT INTO minduel.account (id, status, created_at, updated_at)
SELECT account_id, 'ACTIVE', '2026-01-03T00:00:00Z', '2026-01-03T00:00:00Z'
FROM participants
ON CONFLICT (id) DO NOTHING;

WITH participants(account_id, language, ordinal) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en', 1),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar', 2)
)
INSERT INTO minduel.identity_provider (
    id, account_id, issuer, subject, email_ciphertext, email_verified, created_at
)
SELECT
    md5('minduel-local-provider:' || account_id)::uuid,
    account_id,
    'minduel-local-test-provider',
    'local-participant-' || ordinal,
    digest('local-participant-' || ordinal || '@example.invalid', 'sha256'),
    true,
    '2026-01-03T00:00:00Z'
FROM participants
ON CONFLICT (id) DO UPDATE SET
    account_id = EXCLUDED.account_id,
    issuer = EXCLUDED.issuer,
    subject = EXCLUDED.subject,
    email_ciphertext = EXCLUDED.email_ciphertext,
    email_verified = EXCLUDED.email_verified;

WITH participants(account_id, language, ordinal) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en', 1),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar', 2)
)
INSERT INTO minduel.device (
    id, account_id, display_name, platform, app_version, risk_state, created_at, last_seen_at
)
SELECT
    md5('minduel-local-device:' || account_id)::uuid,
    account_id, 'Local Android ' || ordinal, 'ANDROID', 'local-review', 'TRUSTED',
    '2026-01-03T00:00:00Z', '2026-01-03T00:10:00Z'
FROM participants
ON CONFLICT (id) DO NOTHING;

WITH participants(account_id, language, alias, alias_canonical, avatar_key) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en', 'Local Cedar', 'local cedar', 'profile_avatar_a01'),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar', 'ندى محلية', 'ندى محلية', 'profile_avatar_a02')
)
INSERT INTO minduel.participant_profile (
    account_id, alias, alias_canonical, avatar_id, bio, country_band, education_band,
    language, created_at, updated_at
)
SELECT
    participant.account_id, participant.alias, participant.alias_canonical, avatar.id,
    CASE participant.language
        WHEN 'en' THEN 'Synthetic participant for complete local acceptance flows.'
        ELSE 'مشارك اصطناعي لاختبارات القبول المحلية الكاملة.'
    END,
    'LOCAL_TEST', 'LOCAL_TEST', participant.language,
    '2026-01-03T00:00:00Z', '2026-01-03T00:00:00Z'
FROM participants participant
JOIN minduel.avatar avatar ON avatar.asset_key = participant.avatar_key AND avatar.version = 1
ON CONFLICT (account_id) DO NOTHING;

WITH participants(account_id) AS (
    VALUES ('00000000-0000-4000-8000-000000000101'::uuid),
           ('00000000-0000-4000-8000-000000000102'::uuid)
), fields(field_name, visible, matching_enabled) AS (
    VALUES ('country_band', true, true), ('education_band', false, true), ('bio', true, false)
)
INSERT INTO minduel.profile_setting (id, account_id, field_name, visible, matching_enabled, updated_at)
SELECT md5('minduel-local-profile-setting:' || account_id || ':' || field_name)::uuid,
       account_id, field_name, visible, matching_enabled, '2026-01-03T00:00:00Z'
FROM participants CROSS JOIN fields
ON CONFLICT (account_id, field_name) DO NOTHING;

WITH participants(account_id) AS (
    VALUES ('00000000-0000-4000-8000-000000000101'::uuid),
           ('00000000-0000-4000-8000-000000000102'::uuid)
)
INSERT INTO minduel.adult_eligibility (
    account_id, eligible, method, verified_at, evidence_reference
)
SELECT account_id, true, 'SYNTHETIC_LOCAL_ASSERTION', '2026-01-03T00:00:00Z',
       'local-evidence:' || account_id
FROM participants
ON CONFLICT (account_id) DO NOTHING;

WITH participants(account_id, language) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en'),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar')
), consent_types(consent_type, policy_type) AS (
    VALUES
        ('TERMS', 'TERMS'), ('PRIVACY', 'PRIVACY'), ('COMMUNITY_RULES', 'COMMUNITY_RULES'),
        ('PROFILING', 'PROFILING'), ('MATCHING_USE', 'MATCHING_USE')
)
INSERT INTO minduel.consent_record (
    id, account_id, consent_type, policy_document_id, decision, language,
    recorded_at, source, evidence_json
)
SELECT
    md5('minduel-local-consent:' || participant.account_id || ':' || consent.consent_type)::uuid,
    participant.account_id, consent.consent_type, document.id, 'ACCEPT', participant.language,
    '2026-01-03T00:01:00Z', 'ANDROID_ONBOARDING',
    jsonb_build_object('synthetic', true, 'policyVersion', document.version, 'flow', 'ordinary-registration')
FROM participants participant
CROSS JOIN consent_types consent
JOIN minduel.policy_document document
  ON document.policy_type = consent.policy_type AND document.version = 'local-1.0.0'
ON CONFLICT (id) DO NOTHING;

WITH participants(account_id, language, semantic_version) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en', 'local-acp1-en-1.0.0'),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar', 'local-acp1-ar-1.0.0')
)
INSERT INTO minduel.assessment_progress (
    id, account_id, assessment_version_id, status, last_ordinal,
    client_revision, server_revision, started_at, updated_at, completed_at
)
SELECT
    md5('minduel-local-progress:' || participant.account_id)::uuid,
    participant.account_id, version.id, 'IN_PROGRESS', 0, 0, 0,
    '2026-01-03T00:02:00Z', '2026-01-03T00:02:00Z', NULL
FROM participants participant
JOIN minduel.assessment_version version ON version.semantic_version = participant.semantic_version
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.assessment_response (
    id, progress_id, item_id, answer, client_command_id, answered_at, updated_at
)
SELECT
    md5('minduel-local-response:' || progress.account_id || ':' || item.ordinal)::uuid,
    progress.id, item.id,
    CASE WHEN item.ordinal % 2 = 0 THEN -1 ELSE 1 END,
    md5('minduel-local-response-command:' || progress.account_id || ':' || item.ordinal)::uuid,
    '2026-01-03T00:03:00Z'::timestamptz + (item.ordinal || ' seconds')::interval,
    '2026-01-03T00:03:00Z'::timestamptz + (item.ordinal || ' seconds')::interval
FROM minduel.assessment_progress progress
JOIN minduel.assessment_item item ON item.assessment_version_id = progress.assessment_version_id
WHERE progress.id IN (
    md5('minduel-local-progress:00000000-0000-4000-8000-000000000101')::uuid,
    md5('minduel-local-progress:00000000-0000-4000-8000-000000000102')::uuid
)
AND progress.status = 'IN_PROGRESS'
ON CONFLICT (progress_id, item_id) DO NOTHING;

UPDATE minduel.assessment_progress progress
SET status = 'COMPLETED', last_ordinal = 100, client_revision = 100, server_revision = 100,
    updated_at = '2026-01-03T00:10:00Z', completed_at = '2026-01-03T00:10:00Z'
WHERE progress.id IN (
    md5('minduel-local-progress:00000000-0000-4000-8000-000000000101')::uuid,
    md5('minduel-local-progress:00000000-0000-4000-8000-000000000102')::uuid
)
AND progress.status = 'IN_PROGRESS'
AND 100 = (SELECT count(*) FROM minduel.assessment_response response WHERE response.progress_id = progress.id);

WITH participants(account_id, language, semantic_version, focal_dimension) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'en', 'local-acp1-en-1.0.0', 1),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'ar', 'local-acp1-ar-1.0.0', 2)
), vectors AS (
    SELECT participant.*,
           ('[' || string_agg(
               CASE WHEN dimension_id = focal_dimension THEN '0.65' ELSE '0.0' END,
               ',' ORDER BY dimension_id) || ']')::vector AS values
    FROM participants participant CROSS JOIN generate_series(1, 32) dimension_id
    GROUP BY participant.account_id, participant.language, participant.semantic_version,
             participant.focal_dimension
)
INSERT INTO minduel.affinity_vector (
    id, account_id, assessment_version_id, vector_version, algorithm_version,
    values, confidence_values, quality_flags, matching_enabled, created_at,
    assessment_language, calibration_version
)
SELECT
    md5('minduel-local-affinity:' || vector.account_id)::uuid,
    vector.account_id, version.id, 'local-vector-v1', 'acp1-local-v1', vector.values,
    array_fill(0.900000::numeric, ARRAY[32]),
    jsonb_build_object('synthetic', true, 'completedResponses', 100), true,
    '2026-01-03T00:11:00Z', vector.language, 'local-calibration-v1'
FROM vectors vector
JOIN minduel.assessment_version version ON version.semantic_version = vector.semantic_version
JOIN minduel.assessment_progress progress
  ON progress.account_id = vector.account_id
 AND progress.assessment_version_id = version.id
 AND progress.status = 'COMPLETED'
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.local_seed_manifest (fixture_id, description)
VALUES
    ('minduel-local-participants-v1',
     'Two synthetic ordinary participants with provider, device, onboarding consent, profile and completed assessment state'),
    ('minduel-local-administrators-v1',
     'Eight synthetic OIDC administrator identities, one for each normative local portal role')
ON CONFLICT (fixture_id) DO UPDATE SET
    description = EXCLUDED.description,
    seed_version = EXCLUDED.seed_version,
    seed_hash = EXCLUDED.seed_hash,
    applied_at = '2026-01-01T00:00:00Z';

COMMIT;
