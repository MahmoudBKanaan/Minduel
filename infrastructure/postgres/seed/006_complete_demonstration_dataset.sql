-- Comprehensive deterministic synthetic dataset for local functional demonstrations.
--
-- This file extends seeds 001-005. It deliberately exercises user-facing and
-- operator-facing lifecycle states while keeping all identifiers deterministic.
-- Relative timestamps keep short-retention rows useful whenever the local stack
-- is recreated. This file MUST NOT be applied outside the local environment.
BEGIN;

-- ---------------------------------------------------------------------------
-- Participant population: complete, partial, restricted, suspended, banned,
-- and deletion-pending accounts in both supported languages.
-- ---------------------------------------------------------------------------
WITH demo(ordinal, language, status) AS (
    SELECT g,
           CASE WHEN g <= 10 THEN 'en'::char(2) ELSE 'ar'::char(2) END,
           CASE g
               WHEN 17 THEN 'RESTRICTED'
               WHEN 18 THEN 'SUSPENDED'
               WHEN 19 THEN 'BANNED'
               WHEN 20 THEN 'DELETION_PENDING'
               ELSE 'ACTIVE'
           END
    FROM generate_series(1, 20) g
)
INSERT INTO minduel.account (
    id, status, created_at, updated_at, deletion_requested_at, deleted_at, version
)
SELECT md5('minduel-demo-account:' || ordinal)::uuid,
       status,
       CURRENT_TIMESTAMP - (40 - ordinal) * interval '1 day',
       CURRENT_TIMESTAMP - interval '1 hour',
       CASE WHEN status = 'DELETION_PENDING' THEN CURRENT_TIMESTAMP - interval '2 days' END,
       NULL,
       ordinal
FROM demo
ON CONFLICT (id) DO UPDATE SET
    status = EXCLUDED.status,
    updated_at = EXCLUDED.updated_at,
    deletion_requested_at = EXCLUDED.deletion_requested_at,
    deleted_at = EXCLUDED.deleted_at,
    version = EXCLUDED.version;

INSERT INTO minduel.identity_provider (
    id, account_id, issuer, subject, email_ciphertext, email_verified, created_at
)
SELECT md5('minduel-demo-provider:' || g)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       'minduel-local-test-provider',
       'demo-participant-' || lpad(g::text, 2, '0'),
       convert_to('demo.participant.' || g || '@example.invalid', 'UTF8'),
       g <> 20,
       CURRENT_TIMESTAMP - (40 - g) * interval '1 day'
FROM generate_series(1, 20) g
ON CONFLICT (issuer, subject) DO UPDATE SET
    account_id = EXCLUDED.account_id,
    email_ciphertext = EXCLUDED.email_ciphertext,
    email_verified = EXCLUDED.email_verified;

INSERT INTO minduel.device (
    id, account_id, display_name, platform, app_version, risk_state,
    created_at, last_seen_at, revoked_at
)
SELECT md5('minduel-demo-device:' || g)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       'Demo Android ' || lpad(g::text, 2, '0'),
       'ANDROID', '0.1.0-local',
       CASE WHEN g IN (18, 19) THEN 'ELEVATED' WHEN g = 20 THEN 'HIGH' ELSE 'NORMAL' END,
       CURRENT_TIMESTAMP - (30 - g) * interval '1 day',
       CURRENT_TIMESTAMP - (g % 12) * interval '1 hour',
       CASE WHEN g IN (19, 20) THEN CURRENT_TIMESTAMP - interval '1 day' END
FROM generate_series(1, 20) g
ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    app_version = EXCLUDED.app_version,
    risk_state = EXCLUDED.risk_state,
    last_seen_at = EXCLUDED.last_seen_at,
    revoked_at = EXCLUDED.revoked_at;

WITH avatars AS (
    SELECT id, row_number() OVER (ORDER BY asset_key) AS ordinal
    FROM minduel.avatar
    WHERE lifecycle = 'ACTIVE'
), demo AS (
    SELECT g AS ordinal,
           CASE WHEN g <= 10 THEN 'en'::char(2) ELSE 'ar'::char(2) END AS language
    FROM generate_series(1, 20) g
)
INSERT INTO minduel.participant_profile (
    account_id, alias, alias_canonical, avatar_id, bio, country_band,
    education_band, language, version, created_at, updated_at
)
SELECT md5('minduel-demo-account:' || demo.ordinal)::uuid,
       CASE demo.language
           WHEN 'en' THEN 'Demo Explorer ' || lpad(demo.ordinal::text, 2, '0')
           ELSE 'مشارك تجريبي ' || lpad(demo.ordinal::text, 2, '0')
       END,
       CASE demo.language
           WHEN 'en' THEN 'demo explorer ' || lpad(demo.ordinal::text, 2, '0')
           ELSE 'مشارك تجريبي ' || lpad(demo.ordinal::text, 2, '0')
       END,
       avatar.id,
       CASE demo.language
           WHEN 'en' THEN 'Synthetic profile for local feature demonstrations and UI state testing.'
           ELSE 'ملف اصطناعي للعروض المحلية واختبار حالات واجهة المستخدم.'
       END,
       (ARRAY['LOCAL_CENTRAL','LOCAL_WEST','LOCAL_EAST'])[((demo.ordinal - 1) % 3) + 1],
       (ARRAY['SECONDARY','UNDERGRADUATE','POSTGRADUATE','OTHER'])[((demo.ordinal - 1) % 4) + 1],
       demo.language,
       demo.ordinal,
       CURRENT_TIMESTAMP - (30 - demo.ordinal) * interval '1 day',
       CURRENT_TIMESTAMP - interval '1 hour'
FROM demo
JOIN avatars avatar ON avatar.ordinal = ((demo.ordinal - 1) % 6) + 1
ON CONFLICT (account_id) DO UPDATE SET
    alias = EXCLUDED.alias,
    alias_canonical = EXCLUDED.alias_canonical,
    avatar_id = EXCLUDED.avatar_id,
    bio = EXCLUDED.bio,
    country_band = EXCLUDED.country_band,
    education_band = EXCLUDED.education_band,
    language = EXCLUDED.language,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

WITH fields(field_name, visible, matching_enabled) AS (
    VALUES
        ('bio', true, false),
        ('country_band', true, true),
        ('education_band', false, true)
)
INSERT INTO minduel.profile_setting (
    id, account_id, field_name, visible, matching_enabled, updated_at
)
SELECT md5('minduel-demo-profile-setting:' || g || ':' || field_name)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       field_name,
       CASE WHEN g % 4 = 0 THEN NOT visible ELSE visible END,
       CASE WHEN g % 5 = 0 THEN false ELSE matching_enabled END,
       CURRENT_TIMESTAMP - (g % 24) * interval '1 hour'
FROM generate_series(1, 20) g
CROSS JOIN fields
ON CONFLICT (account_id, field_name) DO UPDATE SET
    visible = EXCLUDED.visible,
    matching_enabled = EXCLUDED.matching_enabled,
    updated_at = EXCLUDED.updated_at;

INSERT INTO minduel.alias_history (
    id, account_id, alias_ciphertext, alias_lookup_hash, changed_at, reason
)
SELECT md5('minduel-demo-alias-history:' || g || ':' || revision)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       convert_to('demo-alias-' || g || '-revision-' || revision, 'UTF8'),
       digest('demo-alias-' || g || '-revision-' || revision, 'sha256'),
       CURRENT_TIMESTAMP - (revision * 5 + g % 5) * interval '1 day',
       CASE revision WHEN 1 THEN 'PARTICIPANT_CHANGE' ELSE 'SUPPORT_CORRECTION' END
FROM generate_series(1, 20) g
CROSS JOIN generate_series(1, 2) revision
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.content_boundary (
    id, account_id, boundary_code, excluded, updated_at
)
SELECT md5('minduel-demo-boundary:' || g || ':' || boundary)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       boundary,
       (g + row_number() OVER (PARTITION BY g ORDER BY boundary))::int % 3 = 0,
       CURRENT_TIMESTAMP - (g % 7) * interval '1 day'
FROM generate_series(1, 20) g
CROSS JOIN (VALUES ('POLITICS'), ('RELIGION'), ('PERSONAL_RELATIONSHIPS'), ('MATURE_THEMES')) b(boundary)
ON CONFLICT (account_id, boundary_code) DO UPDATE SET
    excluded = EXCLUDED.excluded,
    updated_at = EXCLUDED.updated_at;

INSERT INTO minduel.adult_eligibility (
    account_id, eligible, method, verified_at, expires_at, evidence_reference
)
SELECT md5('minduel-demo-account:' || g)::uuid,
       g <> 20,
       'SYNTHETIC_LOCAL_ASSERTION',
       CURRENT_TIMESTAMP - (30 - g) * interval '1 day',
       CURRENT_TIMESTAMP + interval '365 days',
       'demo-adult-evidence:' || lpad(g::text, 2, '0')
FROM generate_series(1, 20) g
ON CONFLICT (account_id) DO UPDATE SET
    eligible = EXCLUDED.eligible,
    method = EXCLUDED.method,
    verified_at = EXCLUDED.verified_at,
    expires_at = EXCLUDED.expires_at,
    evidence_reference = EXCLUDED.evidence_reference;

WITH consent_types(consent_type, policy_type) AS (
    VALUES
        ('TERMS', 'TERMS'),
        ('PRIVACY', 'PRIVACY'),
        ('COMMUNITY_RULES', 'COMMUNITY_RULES'),
        ('PROFILING', 'PROFILING'),
        ('MATCHING_USE', 'MATCHING_USE'),
        ('OPTIONAL_ANALYTICS', 'OPTIONAL_ANALYTICS'),
        ('MARKETING', 'MARKETING')
)
INSERT INTO minduel.consent_record (
    id, account_id, consent_type, policy_document_id, decision, language,
    recorded_at, source, evidence_json
)
SELECT md5('minduel-demo-consent:' || g || ':' || consent_type)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       consent_type,
       policy.id,
       CASE
           WHEN consent_type = 'MARKETING' AND g % 3 <> 0 THEN 'WITHDRAW'
           WHEN consent_type = 'OPTIONAL_ANALYTICS' AND g % 4 = 0 THEN 'WITHDRAW'
           ELSE 'ACCEPT'
       END,
       CASE WHEN g <= 10 THEN 'en'::char(2) ELSE 'ar'::char(2) END,
       CURRENT_TIMESTAMP - (20 - g) * interval '1 day',
       'ANDROID_DEMO_SEED',
       jsonb_build_object('synthetic', true, 'scenario', 'complete-demonstration', 'ordinal', g)
FROM generate_series(1, 18) g
CROSS JOIN consent_types
JOIN minduel.policy_document policy
  ON policy.policy_type = consent_types.policy_type
 AND policy.version = 'local-1.0.0'
ON CONFLICT (id) DO NOTHING;

-- Device sessions and notifications cover active, rotated, revoked, reuse-risk,
-- enabled, disabled, and invalidated states.
INSERT INTO minduel.session (
    id, account_id, device_id, token_family_id, refresh_token_hash, previous_hash,
    issued_at, expires_at, rotated_at, revoked_at, reuse_detected_at
)
SELECT md5('minduel-demo-session:' || g)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       md5('minduel-demo-device:' || g)::uuid,
       md5('minduel-demo-token-family:' || g)::uuid,
       digest('minduel-demo-refresh:' || g, 'sha256'),
       CASE WHEN g >= 13 THEN digest('minduel-demo-previous:' || g, 'sha256') END,
       CURRENT_TIMESTAMP - interval '2 days',
       CURRENT_TIMESTAMP + interval '28 days',
       CASE WHEN g >= 13 THEN CURRENT_TIMESTAMP - interval '1 day' END,
       CASE WHEN g IN (15, 16, 17, 18) THEN CURRENT_TIMESTAMP - interval '6 hours' END,
       CASE WHEN g IN (17, 18) THEN CURRENT_TIMESTAMP - interval '5 hours' END
FROM generate_series(1, 18) g
ON CONFLICT (id) DO UPDATE SET
    expires_at = EXCLUDED.expires_at,
    rotated_at = EXCLUDED.rotated_at,
    revoked_at = EXCLUDED.revoked_at,
    reuse_detected_at = EXCLUDED.reuse_detected_at;

INSERT INTO minduel.push_token (
    id, account_id, device_id, provider, token_ciphertext, token_lookup_hash,
    app_version, created_at, last_used_at, invalidated_at
)
SELECT md5('minduel-demo-push:' || g)::uuid,
       md5('minduel-demo-account:' || g)::uuid,
       md5('minduel-demo-device:' || g)::uuid,
       'FCM',
       convert_to('minduel-demo-fcm-token-' || g, 'UTF8'),
       digest('minduel-demo-fcm-token-' || g, 'sha256'),
       '0.1.0-local',
       CURRENT_TIMESTAMP - interval '10 days',
       CURRENT_TIMESTAMP - (g % 5) * interval '1 day',
       CASE WHEN g IN (16, 17, 18) THEN CURRENT_TIMESTAMP - interval '1 day' END
FROM generate_series(1, 18) g
ON CONFLICT (provider, token_lookup_hash) DO UPDATE SET
    last_used_at = EXCLUDED.last_used_at,
    invalidated_at = EXCLUDED.invalidated_at;

INSERT INTO minduel.notification_preference (
    account_id, match_enabled, security_enabled, moderation_enabled,
    operations_enabled, marketing_enabled, version, updated_at
)
SELECT md5('minduel-demo-account:' || g)::uuid,
       g % 5 <> 0,
       true,
       g % 3 <> 0,
       g % 4 <> 0,
       g % 3 = 0,
       g,
       CURRENT_TIMESTAMP - interval '1 hour'
FROM generate_series(1, 20) g
ON CONFLICT (account_id) DO UPDATE SET
    match_enabled = EXCLUDED.match_enabled,
    security_enabled = EXCLUDED.security_enabled,
    moderation_enabled = EXCLUDED.moderation_enabled,
    operations_enabled = EXCLUDED.operations_enabled,
    marketing_enabled = EXCLUDED.marketing_enabled,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

-- Assessment states: twelve complete vectors, two resumable drafts, two
-- invalidated attempts, and four accounts that have not started.
WITH assessment_demo(ordinal, language, semantic_version, status, answered_items) AS (
    SELECT g,
           CASE WHEN g <= 10 THEN 'en'::char(2) ELSE 'ar'::char(2) END,
           CASE WHEN g <= 10 THEN 'local-acp1-en-1.0.0' ELSE 'local-acp1-ar-1.0.0' END,
           CASE
               WHEN g BETWEEN 1 AND 6 OR g BETWEEN 11 AND 16 THEN 'COMPLETED'
               WHEN g IN (7, 17) THEN 'IN_PROGRESS'
               WHEN g IN (8, 18) THEN 'INVALIDATED'
           END,
           CASE
               WHEN g BETWEEN 1 AND 6 OR g BETWEEN 11 AND 16 THEN 100
               WHEN g IN (7, 17) THEN 35
               WHEN g IN (8, 18) THEN 12
           END
    FROM generate_series(1, 20) g
)
INSERT INTO minduel.assessment_progress (
    id, account_id, assessment_version_id, status, last_ordinal,
    client_revision, server_revision, started_at, updated_at, completed_at
)
SELECT md5('minduel-demo-assessment-progress:' || demo.ordinal)::uuid,
       md5('minduel-demo-account:' || demo.ordinal)::uuid,
       version.id,
       'IN_PROGRESS',
       demo.answered_items,
       demo.answered_items,
       demo.answered_items,
       CURRENT_TIMESTAMP - interval '4 days',
       CURRENT_TIMESTAMP - interval '2 days',
       NULL
FROM assessment_demo demo
JOIN minduel.assessment_version version ON version.semantic_version = demo.semantic_version
WHERE demo.status IS NOT NULL
ON CONFLICT (id) DO UPDATE SET
    status = EXCLUDED.status,
    last_ordinal = EXCLUDED.last_ordinal,
    client_revision = EXCLUDED.client_revision,
    server_revision = EXCLUDED.server_revision,
    updated_at = EXCLUDED.updated_at,
    completed_at = EXCLUDED.completed_at;

INSERT INTO minduel.assessment_response (
    id, progress_id, item_id, answer, client_command_id, answered_at, updated_at
)
SELECT md5('minduel-demo-assessment-response:' || progress.account_id || ':' || item.ordinal)::uuid,
       progress.id,
       item.id,
       CASE WHEN item.ordinal % 2 = 0 THEN -1 ELSE 1 END,
       md5('minduel-demo-assessment-command:' || progress.account_id || ':' || item.ordinal)::uuid,
       progress.started_at + item.ordinal * interval '45 seconds',
       progress.started_at + item.ordinal * interval '45 seconds'
FROM minduel.assessment_progress progress
JOIN minduel.assessment_item item ON item.assessment_version_id = progress.assessment_version_id
WHERE progress.id::text IN (
    SELECT md5('minduel-demo-assessment-progress:' || g)::uuid::text
    FROM generate_series(1, 20) g
)
  AND item.ordinal <= progress.last_ordinal
ON CONFLICT (progress_id, item_id) DO NOTHING;

-- Responses may only be written while a progress record is active. Move each
-- scenario to its final lifecycle state after its deterministic answers exist.
WITH assessment_demo(ordinal, final_status) AS (
    SELECT g,
           CASE
               WHEN g BETWEEN 1 AND 6 OR g BETWEEN 11 AND 16 THEN 'COMPLETED'
               WHEN g IN (8, 18) THEN 'INVALIDATED'
               ELSE 'IN_PROGRESS'
           END
    FROM generate_series(1, 20) g
    WHERE g NOT IN (9, 10, 19, 20)
)
UPDATE minduel.assessment_progress progress
SET status = demo.final_status,
    completed_at = CASE WHEN demo.final_status = 'COMPLETED'
                        THEN CURRENT_TIMESTAMP - interval '2 days' END,
    updated_at = CURRENT_TIMESTAMP - interval '2 days'
FROM assessment_demo demo
WHERE progress.id = md5('minduel-demo-assessment-progress:' || demo.ordinal)::uuid;

WITH completed AS (
    SELECT progress.account_id, progress.assessment_version_id, version.language,
           row_number() OVER (ORDER BY progress.account_id) AS vector_ordinal
    FROM minduel.assessment_progress progress
    JOIN minduel.assessment_version version ON version.id = progress.assessment_version_id
    WHERE progress.status = 'COMPLETED'
      AND progress.id::text IN (
          SELECT md5('minduel-demo-assessment-progress:' || g)::uuid::text
          FROM generate_series(1, 20) g
      )
), vectors AS (
    SELECT completed.*,
           ('[' || string_agg(
               CASE
                   WHEN dimension_id = 1 + ((vector_ordinal - 1) % 32)
                       THEN round((0.35 + vector_ordinal * 0.03)::numeric, 2)::text
                   WHEN dimension_id = 1 + (vector_ordinal % 32) THEN '-0.25'
                   ELSE '0.05'
               END,
               ',' ORDER BY dimension_id
           ) || ']')::vector AS values
    FROM completed CROSS JOIN generate_series(1, 32) dimension_id
    GROUP BY completed.account_id, completed.assessment_version_id,
             completed.language, completed.vector_ordinal
)
INSERT INTO minduel.affinity_vector (
    id, account_id, assessment_version_id, vector_version, algorithm_version,
    values, confidence_values, quality_flags, matching_enabled, created_at,
    assessment_language, calibration_version
)
SELECT md5('minduel-demo-affinity-vector:' || account_id)::uuid,
       account_id,
       assessment_version_id,
       'demo-vector-v1',
       'acp1-local-v1',
       values,
       array_fill(round((0.70 + (vector_ordinal % 4) * 0.07)::numeric, 2), ARRAY[32]),
       jsonb_build_object(
           'synthetic', true,
           'scenario', 'complete-demonstration',
           'confidenceBand', (ARRAY['MEDIUM','HIGH','HIGH'])[((vector_ordinal - 1) % 3) + 1]
       ),
       true,
       CURRENT_TIMESTAMP - interval '2 days',
       language,
       'local-calibration-v1'
FROM vectors
ON CONFLICT (id) DO UPDATE SET
    values = EXCLUDED.values,
    confidence_values = EXCLUDED.confidence_values,
    quality_flags = EXCLUDED.quality_flags,
    matching_enabled = EXCLUDED.matching_enabled,
    created_at = EXCLUDED.created_at;

INSERT INTO minduel.assessment_response_purge_job (
    vector_id, account_id, assessment_version_id, vector_created_at, purge_at, completed_at
)
SELECT vector.id, vector.account_id, vector.assessment_version_id,
       vector.created_at, vector.created_at + interval '90 days', NULL
FROM minduel.affinity_vector vector
WHERE vector.id::text IN (
    SELECT md5('minduel-demo-affinity-vector:' || g)::uuid::text
    FROM generate_series(1, 20) g
)
ON CONFLICT (vector_id) DO UPDATE SET
    vector_created_at = EXCLUDED.vector_created_at,
    purge_at = EXCLUDED.purge_at,
    completed_at = NULL;

WITH completed AS (
    SELECT md5('minduel-demo-account:' || g)::uuid AS account_id,
           row_number() OVER (ORDER BY g) AS ordinal
    FROM generate_series(1, 20) g
    WHERE g BETWEEN 1 AND 6 OR g BETWEEN 11 AND 16
), totals AS (
    SELECT account_id,
           (((ordinal - 1) % 10) * 100 + 25)::numeric(7,2) AS total_experience
    FROM completed
)
INSERT INTO minduel.participant_progression (
    account_id, total_experience, title_index, version, updated_at
)
SELECT account_id,
       total_experience,
       LEAST(floor(total_experience / 100)::int, 9),
       1,
       CURRENT_TIMESTAMP - interval '1 day'
FROM totals
ON CONFLICT (account_id) DO UPDATE SET
    total_experience = EXCLUDED.total_experience,
    title_index = EXCLUDED.title_index,
    version = EXCLUDED.version,
    updated_at = EXCLUDED.updated_at;

-- Expired/revoked admin sessions and application lifecycle rows allow the
-- security and operations screens to demonstrate historical states safely.
WITH admins AS (
    SELECT id, row_number() OVER (ORDER BY id) AS ordinal
    FROM minduel.local_admin_identity
    ORDER BY id
    LIMIT 8
)
INSERT INTO minduel.admin_session (
    id, admin_identity_id, token_hash, created_at, last_seen_at,
    inactivity_expires_at, expires_at, step_up_expires_at, revoked_at, version
)
SELECT md5('minduel-demo-admin-session:' || ordinal)::uuid,
       id,
       encode(digest('minduel-demo-admin-session-token:' || ordinal, 'sha256'), 'hex'),
       CURRENT_TIMESTAMP - interval '40 days',
       CURRENT_TIMESTAMP - interval '39 days',
       CURRENT_TIMESTAMP - interval '38 days',
       CURRENT_TIMESTAMP - interval '10 days',
       CURRENT_TIMESTAMP - interval '35 days',
       CASE WHEN ordinal % 2 = 0 THEN CURRENT_TIMESTAMP - interval '30 days' END,
       ordinal
FROM admins
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.application_instance (
    instance_id, state, started_at, draining_at, terminated_at
)
VALUES
    ('demo-instance-running', 'RUNNING', CURRENT_TIMESTAMP - interval '2 hours', NULL, NULL),
    ('demo-instance-draining', 'DRAINING', CURRENT_TIMESTAMP - interval '3 hours', CURRENT_TIMESTAMP - interval '1 hour', NULL),
    ('demo-instance-terminated', 'TERMINATED', CURRENT_TIMESTAMP - interval '4 hours', CURRENT_TIMESTAMP - interval '2 hours', CURRENT_TIMESTAMP - interval '1 hour')
ON CONFLICT (instance_id) DO UPDATE SET
    state = EXCLUDED.state,
    started_at = EXCLUDED.started_at,
    draining_at = EXCLUDED.draining_at,
    terminated_at = EXCLUDED.terminated_at;

-- ---------------------------------------------------------------------------
-- Catalogue depth: six topics per language, including active and controlled
-- non-active lifecycle states, plus draft/review/approved/suspended/retired
-- questions for the management workflows.
-- ---------------------------------------------------------------------------
WITH topics(ordinal, slug) AS (
    VALUES (1, 'technology-futures'), (2, 'everyday-decisions'),
           (3, 'culture-and-stories'), (4, 'creative-thinking'),
           (5, 'science-wonders'), (6, 'community-dilemmas')
), releases AS (
    SELECT language, ordinal, slug
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN topics
)
INSERT INTO minduel.competition (id, stable_key, created_at)
SELECT md5('minduel-demo-competition:' || language || ':' || slug)::uuid,
       'demo-' || language || '-' || slug,
       CURRENT_TIMESTAMP - interval '60 days'
FROM releases
ON CONFLICT (stable_key) DO NOTHING;

WITH topics(ordinal, slug) AS (
    VALUES (1, 'technology-futures'), (2, 'everyday-decisions'),
           (3, 'culture-and-stories'), (4, 'creative-thinking'),
           (5, 'science-wonders'), (6, 'community-dilemmas')
), releases AS (
    SELECT language, ordinal, slug
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN topics
)
INSERT INTO minduel.competition_version (
    id, competition_id, version, language, lifecycle, difficulty,
    duration_minutes, safety_class, content_hash, author_id, approver_id,
    activated_at, lock_version
)
SELECT md5('minduel-demo-competition-version:' || language || ':' || slug)::uuid,
       md5('minduel-demo-competition:' || language || ':' || slug)::uuid,
       1,
       language,
       'DRAFT',
       (ARRAY['FOUNDATIONAL','INTERMEDIATE','ADVANCED'])[((ordinal - 1) % 3) + 1],
       15 + ordinal * 5,
       CASE WHEN ordinal IN (3, 6) THEN 'GUIDED_DISCUSSION' ELSE 'GENERAL_AUDIENCE' END,
       encode(digest('minduel-demo-competition-version:' || language || ':' || slug, 'sha256'), 'hex'),
       '00000000-0000-4000-8000-000000000001'::uuid,
       CASE WHEN ordinal IN (1, 2, 3, 4, 6) THEN '00000000-0000-4000-8000-000000000002'::uuid END,
       NULL,
       ordinal
FROM releases
ON CONFLICT (competition_id, version, language) DO NOTHING;

WITH topics(ordinal, slug, title_en, title_ar, description_en, description_ar) AS (
    VALUES
        (1, 'technology-futures', 'Technology Futures', 'مستقبل التقنية', 'Explore how technology may shape ordinary life.', 'استكشف كيف قد تشكل التقنية حياتنا اليومية.'),
        (2, 'everyday-decisions', 'Everyday Decisions', 'قرارات يومية', 'Compare practical choices and the reasons behind them.', 'قارن بين الخيارات العملية والأسباب التي تقف خلفها.'),
        (3, 'culture-and-stories', 'Culture and Stories', 'الثقافة والحكايات', 'Share respectful perspectives on stories and traditions.', 'شارك وجهات نظر محترمة حول الحكايات والتقاليد.'),
        (4, 'creative-thinking', 'Creative Thinking', 'التفكير الإبداعي', 'Invent, imagine, and explain an original possibility.', 'ابتكر وتخيل واشرح احتمالاً أصيلاً.'),
        (5, 'science-wonders', 'Science Wonders', 'روائع العلوم', 'Discuss interesting scientific ideas without specialist knowledge.', 'ناقش أفكاراً علمية ممتعة دون حاجة إلى معرفة متخصصة.'),
        (6, 'community-dilemmas', 'Community Dilemmas', 'معضلات المجتمع', 'Consider balanced responses to fictional community choices.', 'فكر في استجابات متوازنة لخيارات مجتمعية خيالية.')
), releases AS (
    SELECT language, topics.*
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN topics
)
INSERT INTO minduel.competition_localisation (
    competition_version_id, title, description, examples, warnings
)
SELECT md5('minduel-demo-competition-version:' || language || ':' || slug)::uuid,
       CASE language WHEN 'en' THEN title_en ELSE title_ar END,
       CASE language WHEN 'en' THEN description_en ELSE description_ar END,
       jsonb_build_array(CASE language WHEN 'en' THEN 'Explain one reason and one example.' ELSE 'اشرح سبباً واحداً ومثالاً واحداً.' END),
       CASE WHEN ordinal IN (3, 6)
           THEN jsonb_build_array(CASE language WHEN 'en' THEN 'Keep personal examples non-identifying.' ELSE 'اجعل الأمثلة الشخصية غير معرّفة للهوية.' END)
           ELSE '[]'::jsonb
       END
FROM releases
ON CONFLICT (competition_version_id) DO UPDATE SET
    title = EXCLUDED.title,
    description = EXCLUDED.description,
    examples = EXCLUDED.examples,
    warnings = EXCLUDED.warnings;

WITH topics(ordinal, slug) AS (
    VALUES (1, 'technology-futures'), (2, 'everyday-decisions'),
           (3, 'culture-and-stories'), (4, 'creative-thinking'),
           (5, 'science-wonders'), (6, 'community-dilemmas')
), vectors AS (
    SELECT language, ordinal, slug,
           ('[' || string_agg(
               CASE WHEN dimension_id = 1 + ((ordinal * 4 - 1) % 32) THEN '0.75'
                    WHEN dimension_id = 1 + ((ordinal * 4) % 32) THEN '0.35'
                    ELSE '0.0' END,
               ',' ORDER BY dimension_id
           ) || ']')::vector AS values
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN topics
    CROSS JOIN generate_series(1, 32) dimension_id
    GROUP BY language, ordinal, slug
)
INSERT INTO minduel.competition_vector (competition_version_id, values, algorithm_version)
SELECT md5('minduel-demo-competition-version:' || language || ':' || slug)::uuid,
       values,
       'local-affinity-v1'
FROM vectors
WHERE NOT EXISTS (
    SELECT 1
    FROM minduel.competition_vector existing
    WHERE existing.competition_version_id =
          md5('minduel-demo-competition-version:' || vectors.language || ':' || vectors.slug)::uuid
)
ON CONFLICT (competition_version_id) DO NOTHING;

WITH releases AS (
    SELECT version.id, version.language
    FROM minduel.competition_version version
    JOIN minduel.competition competition ON competition.id = version.competition_id
    WHERE competition.stable_key LIKE 'demo-%'
), questions AS (
    SELECT version.id, version.language,
           row_number() OVER (PARTITION BY version.language ORDER BY version.id) AS ordinal
    FROM minduel.question_version version
    WHERE version.lifecycle = 'ACTIVE'
      AND version.source_ref = 'synthetic-local-catalogue-v1'
)
INSERT INTO minduel.competition_question (
    competition_version_id, question_version_id, weight
)
SELECT releases.id,
       questions.id,
       round((0.70 + ((questions.ordinal - 1) % 4) * 0.10)::numeric, 5)
FROM releases
JOIN questions ON questions.language = releases.language
WHERE questions.ordinal <= 12
ON CONFLICT (competition_version_id, question_version_id) DO UPDATE SET
    weight = EXCLUDED.weight;

WITH topics(ordinal, slug) AS (
    VALUES (1, 'technology-futures'), (2, 'everyday-decisions'),
           (3, 'culture-and-stories'), (4, 'creative-thinking'),
           (5, 'science-wonders'), (6, 'community-dilemmas')
), releases AS (
    SELECT language, ordinal, slug
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN topics
)
UPDATE minduel.competition_version version
SET lifecycle = CASE WHEN releases.ordinal <= 4 THEN 'ACTIVE'
                     WHEN releases.ordinal = 5 THEN 'IN_REVIEW'
                     ELSE 'SUSPENDED' END,
    approver_id = CASE WHEN releases.ordinal IN (1, 2, 3, 4, 6)
                       THEN '00000000-0000-4000-8000-000000000002'::uuid END,
    activated_at = CASE WHEN releases.ordinal IN (1, 2, 3, 4, 6)
                        THEN CURRENT_TIMESTAMP - interval '30 days' END
FROM releases
WHERE version.id = md5(
          'minduel-demo-competition-version:' || releases.language || ':' || releases.slug
      )::uuid
  AND version.lifecycle = 'DRAFT';

WITH drafts(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN generate_series(1, 5) ordinal
)
INSERT INTO minduel.question (id, stable_key, created_at, retired_at)
SELECT md5('minduel-demo-managed-question:' || language || ':' || ordinal)::uuid,
       'demo-managed-' || language || '-' || lpad(ordinal::text, 2, '0'),
       CURRENT_TIMESTAMP - interval '20 days',
       CASE WHEN ordinal = 5 THEN CURRENT_TIMESTAMP - interval '1 day' END
FROM drafts
ON CONFLICT (stable_key) DO NOTHING;

WITH drafts(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN generate_series(1, 5) ordinal
)
INSERT INTO minduel.question_version (
    id, question_id, version, language, lifecycle, difficulty, safety_class,
    scoring_guidance, source_ref, licence_ref, content_hash,
    author_id, approver_id, activated_at, lock_version
)
SELECT md5('minduel-demo-managed-question-version:' || language || ':' || ordinal)::uuid,
       md5('minduel-demo-managed-question:' || language || ':' || ordinal)::uuid,
       1,
       language,
       (ARRAY['DRAFT','IN_REVIEW','APPROVED','SUSPENDED','RETIRED'])[ordinal],
       (ARRAY['FOUNDATIONAL','INTERMEDIATE','ADVANCED'])[((ordinal - 1) % 3) + 1],
       CASE WHEN ordinal = 4 THEN 'GUIDED_DISCUSSION' ELSE 'GENERAL_AUDIENCE' END,
       CASE language
           WHEN 'en' THEN 'Score clarity and respectful reasoning, never viewpoint agreement.'
           ELSE 'قيّم الوضوح والاستدلال المحترم، وليس الاتفاق مع الرأي.'
       END,
       'synthetic-demo-managed-content-v1',
       'CC0-1.0-synthetic-local',
       encode(digest('minduel-demo-managed-question-version:' || language || ':' || ordinal, 'sha256'), 'hex'),
       '00000000-0000-4000-8000-000000000001'::uuid,
       CASE WHEN ordinal >= 3 THEN '00000000-0000-4000-8000-000000000002'::uuid END,
       CASE WHEN ordinal >= 4 THEN CURRENT_TIMESTAMP - interval '10 days' END,
       ordinal
FROM drafts
ON CONFLICT (question_id, version, language) DO UPDATE SET
    lifecycle = EXCLUDED.lifecycle,
    approver_id = EXCLUDED.approver_id,
    activated_at = EXCLUDED.activated_at,
    lock_version = EXCLUDED.lock_version;

WITH drafts(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN generate_series(1, 5) ordinal
)
INSERT INTO minduel.question_localisation (
    question_version_id, wording, explanation, tags
)
SELECT md5('minduel-demo-managed-question-version:' || language || ':' || ordinal)::uuid,
       CASE language
           WHEN 'en' THEN 'Managed demo question ' || ordinal || ': what would you choose, and why?'
           ELSE 'سؤال العرض المُدار ' || ordinal || ': ماذا ستختار، ولماذا؟'
       END,
       CASE language
           WHEN 'en' THEN 'This synthetic item exists to demonstrate the complete editorial lifecycle.'
           ELSE 'هذا العنصر الاصطناعي موجود لعرض دورة التحرير الكاملة.'
       END,
       jsonb_build_array('synthetic', 'management', 'lifecycle-' || ordinal)
FROM drafts
ON CONFLICT (question_version_id) DO UPDATE SET
    wording = EXCLUDED.wording,
    explanation = EXCLUDED.explanation,
    tags = EXCLUDED.tags;

WITH drafts(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'::char(2)), ('ar'::char(2))) languages(language)
    CROSS JOIN generate_series(1, 5) ordinal
), targets AS (
    SELECT language, ordinal,
           ('[' || string_agg(
               CASE WHEN dimension_id = ordinal THEN '0.50' ELSE '0.0' END,
               ',' ORDER BY dimension_id
           ) || ']')::vector AS values
    FROM drafts CROSS JOIN generate_series(1, 32) dimension_id
    GROUP BY language, ordinal
)
INSERT INTO minduel.question_affinity_target (
    question_version_id, values, neutral, algorithm_version
)
SELECT md5('minduel-demo-managed-question-version:' || language || ':' || ordinal)::uuid,
       CASE WHEN ordinal = 1 THEN NULL ELSE values END,
       ordinal = 1,
       'local-affinity-v1'
FROM targets
ON CONFLICT (question_version_id) DO UPDATE SET
    values = EXCLUDED.values,
    neutral = EXCLUDED.neutral,
    algorithm_version = EXCLUDED.algorithm_version;

-- ---------------------------------------------------------------------------
-- Eight complete history scenarios for the English acceptance participant.
-- Outcomes include both winner directions, draws, a three-strike penalty,
-- double disqualification, and no contest.
-- ---------------------------------------------------------------------------
WITH pairs AS (
    SELECT g,
           LEAST('00000000-0000-4000-8000-000000000101'::uuid,
                 md5('minduel-demo-account:' || g)::uuid) AS account_a,
           GREATEST('00000000-0000-4000-8000-000000000101'::uuid,
                    md5('minduel-demo-account:' || g)::uuid) AS account_b
    FROM generate_series(1, 8) g
)
INSERT INTO minduel.match_reservation (
    id, account_a_id, account_b_id, mode, language, competition_version_id,
    algorithm_version, score_components, lease_version, reserved_at, expires_at,
    state, account_a_decision, account_b_decision
)
SELECT md5('minduel-demo-history-match:' || g)::uuid,
       account_a,
       account_b,
       'COMPETITION',
       'en',
       md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
       'demo-match-v1',
       jsonb_build_object('synthetic', true, 'scenario', g, 'affinity', 0.65 + g * 0.02),
       1,
       CURRENT_TIMESTAMP - (g + 1) * interval '1 day',
       CURRENT_TIMESTAMP - (g + 1) * interval '1 day' + interval '20 seconds',
       'ACCEPTED',
       'ACCEPT',
       'ACCEPT'
FROM pairs
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.battle (
    id, match_reservation_id, language, competition_version_id, state,
    current_round, sequence, version, battle_rule_version,
    scoring_rule_version, progression_rule_version,
    created_at, started_at, completed_at, termination_reason
)
SELECT md5('minduel-demo-history-battle:' || g)::uuid,
       md5('minduel-demo-history-match:' || g)::uuid,
       'en',
       md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
       CASE WHEN g = 8 THEN 'TERMINATED' ELSE 'COMPLETED' END,
       CASE WHEN g = 8 THEN 0 ELSE 10 END,
       CASE WHEN g = 8 THEN 4 ELSE 200 + g END,
       1,
       'local-battle-v1',
       'local-peer-scoring-v1',
       'local-progression-v1',
       CURRENT_TIMESTAMP - (g + 1) * interval '1 day',
       CURRENT_TIMESTAMP - (g + 1) * interval '1 day' + interval '1 minute',
       CURRENT_TIMESTAMP - g * interval '1 day',
       CASE WHEN g = 8 THEN 'SYNTHETIC_NO_CONTEST' END
FROM generate_series(1, 8) g
ON CONFLICT (id) DO NOTHING;

WITH seats AS (
    SELECT g, seat,
           CASE seat
               WHEN 'A' THEN reservation.account_a_id
               ELSE reservation.account_b_id
           END AS account_id
    FROM generate_series(1, 8) g
    JOIN minduel.match_reservation reservation
      ON reservation.id = md5('minduel-demo-history-match:' || g)::uuid
    CROSS JOIN (VALUES ('A'::char(1)), ('B'::char(1))) seat_values(seat)
)
INSERT INTO minduel.battle_participant (
    id, battle_id, account_id, seat, public_alias_snapshot, avatar_snapshot,
    connected, joined_at, left_at
)
SELECT md5('minduel-demo-history-participant:' || g || ':' || seat)::uuid,
       md5('minduel-demo-history-battle:' || g)::uuid,
       seats.account_id,
       seat,
       profile.alias,
       profile.avatar_id,
       false,
       CURRENT_TIMESTAMP - (g + 1) * interval '1 day' + interval '1 minute',
       CURRENT_TIMESTAMP - g * interval '1 day'
FROM seats
JOIN minduel.participant_profile profile ON profile.account_id = seats.account_id
ON CONFLICT (battle_id, seat) DO NOTHING;

WITH questions AS (
    SELECT array_agg(id ORDER BY id) AS ids
    FROM (
        SELECT id
        FROM minduel.question_version
        WHERE language = 'en' AND lifecycle = 'ACTIVE'
        ORDER BY id
        LIMIT 10
    ) selected
)
INSERT INTO minduel.question_set (
    id, battle_id, competition_version_id, protected_seed_reference,
    selection_version, formula_version, question_version_ids, created_at
)
SELECT md5('minduel-demo-history-question-set:' || g)::uuid,
       md5('minduel-demo-history-battle:' || g)::uuid,
       md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
       encode(digest('minduel-demo-history-question-set:' || g, 'sha256'), 'hex'),
       'demo-selection-v1',
       'demo-question-score-v1',
       questions.ids,
       CURRENT_TIMESTAMP - (g + 1) * interval '1 day' + interval '2 minutes'
FROM generate_series(1, 7) g
CROSS JOIN questions
ON CONFLICT (battle_id) DO NOTHING;

WITH questions AS (
    SELECT array_agg(id ORDER BY id) AS ids
    FROM (
        SELECT id
        FROM minduel.question_version
        WHERE language = 'en' AND lifecycle = 'ACTIVE'
        ORDER BY id
        LIMIT 10
    ) selected
)
INSERT INTO minduel.battle_round (
    id, battle_id, round_number, question_version_id, first_speaker_seat,
    state, started_at, completed_at
)
SELECT md5('minduel-demo-history-round:' || battle_no || ':' || round_no)::uuid,
       md5('minduel-demo-history-battle:' || battle_no)::uuid,
       round_no,
       questions.ids[round_no],
       CASE WHEN round_no % 2 = 1 THEN 'A'::char(1) ELSE 'B'::char(1) END,
       'COMPLETED',
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes',
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + interval '8 minutes'
FROM generate_series(1, 7) battle_no
CROSS JOIN generate_series(1, 10) round_no
CROSS JOIN questions
ON CONFLICT (battle_id, round_number) DO NOTHING;

WITH turns AS (
    SELECT battle_no, round_no, turn_no,
           CASE
               WHEN (round_no % 2 = 1 AND turn_no = 1) OR (round_no % 2 = 0 AND turn_no = 2)
                   THEN 'A'::char(1)
               ELSE 'B'::char(1)
           END AS speaker_seat
    FROM generate_series(1, 7) battle_no
    CROSS JOIN generate_series(1, 10) round_no
    CROSS JOIN generate_series(1, 2) turn_no
)
INSERT INTO minduel.answer_turn (
    id, battle_round_id, speaker_participant_id, ordinal, state,
    started_at, completed_at, timed_out
)
SELECT md5('minduel-demo-history-turn:' || battle_no || ':' || round_no || ':' || turn_no)::uuid,
       md5('minduel-demo-history-round:' || battle_no || ':' || round_no)::uuid,
       md5('minduel-demo-history-participant:' || battle_no || ':' || speaker_seat)::uuid,
       turn_no,
       'COMPLETED',
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + (turn_no - 1) * interval '3 minutes',
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + turn_no * interval '3 minutes',
       false
FROM turns
ON CONFLICT (battle_round_id, ordinal) DO NOTHING;

WITH scores AS (
    SELECT battle_no, round_no, turn_no,
           CASE
               WHEN (round_no % 2 = 1 AND turn_no = 1) OR (round_no % 2 = 0 AND turn_no = 2)
                   THEN 'A'::char(1)
               ELSE 'B'::char(1)
           END AS recipient_seat
    FROM generate_series(1, 7) battle_no
    CROSS JOIN generate_series(1, 10) round_no
    CROSS JOIN generate_series(1, 2) turn_no
), scored AS (
    SELECT *,
           CASE recipient_seat WHEN 'A' THEN 'B'::char(1) ELSE 'A'::char(1) END AS scorer_seat,
           CASE battle_no
               WHEN 1 THEN CASE recipient_seat WHEN 'A' THEN 8 ELSE 6 END
               WHEN 2 THEN CASE recipient_seat WHEN 'A' THEN 5 + CASE WHEN round_no <= 5 THEN 1 ELSE 0 END ELSE 8 + CASE WHEN round_no <= 5 THEN 1 ELSE 0 END END
               WHEN 3 THEN 7
               WHEN 4 THEN 8
               WHEN 5 THEN CASE recipient_seat WHEN 'A' THEN 9 ELSE 7 END
               WHEN 6 THEN CASE recipient_seat WHEN 'A' THEN 4 + CASE WHEN round_no <= 5 THEN 1 ELSE 0 END ELSE 7 + CASE WHEN round_no <= 5 THEN 1 ELSE 0 END END
               ELSE CASE WHEN round_no <= 5 THEN 7 ELSE 6 END
           END AS score
    FROM scores
)
INSERT INTO minduel.peer_score (
    id, battle_id, battle_round_id, answer_turn_id,
    scorer_participant_id, recipient_participant_id, score,
    client_command_id, submitted_at, locked_at, revealed_at
)
SELECT md5('minduel-demo-history-score:' || battle_no || ':' || round_no || ':' || scorer_seat)::uuid,
       md5('minduel-demo-history-battle:' || battle_no)::uuid,
       md5('minduel-demo-history-round:' || battle_no || ':' || round_no)::uuid,
       md5('minduel-demo-history-turn:' || battle_no || ':' || round_no || ':' || turn_no)::uuid,
       md5('minduel-demo-history-participant:' || battle_no || ':' || scorer_seat)::uuid,
       md5('minduel-demo-history-participant:' || battle_no || ':' || recipient_seat)::uuid,
       score,
       md5('minduel-demo-history-score-command:' || battle_no || ':' || round_no || ':' || scorer_seat)::uuid,
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + interval '7 minutes',
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + interval '7 minutes 5 seconds',
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + interval '7 minutes 10 seconds'
FROM scored
ON CONFLICT (battle_id, battle_round_id, scorer_participant_id) DO NOTHING;

WITH score_rows AS (
    SELECT battle_no, round_no, scorer_seat,
           md5('minduel-demo-history-score:' || battle_no || ':' || round_no || ':' || scorer_seat)::uuid AS score_id,
           CASE scorer_seat WHEN 'A' THEN 'B'::char(1) ELSE 'A'::char(1) END AS recipient_seat
    FROM generate_series(1, 7) battle_no
    CROSS JOIN generate_series(1, 10) round_no
    CROSS JOIN (VALUES ('A'::char(1)), ('B'::char(1))) seats(scorer_seat)
), responses AS (
    SELECT *,
           CASE
               WHEN battle_no = 4 AND round_no <= 5 THEN 'UNFAIR'
               WHEN battle_no = 5 AND scorer_seat = 'B' AND round_no <= 3 THEN 'UNFAIR'
               WHEN battle_no IN (1, 2) AND round_no = 10 THEN 'NO_RESPONSE'
               ELSE 'FAIR'
           END AS response
    FROM score_rows
)
INSERT INTO minduel.fairness_response (
    id, peer_score_id, recipient_participant_id, response,
    client_command_id, submitted_at, strike_generated
)
SELECT md5('minduel-demo-history-fairness:' || battle_no || ':' || round_no || ':' || scorer_seat)::uuid,
       score_id,
       md5('minduel-demo-history-participant:' || battle_no || ':' || recipient_seat)::uuid,
       response,
       CASE WHEN response = 'NO_RESPONSE' THEN NULL
            ELSE md5('minduel-demo-history-fairness-command:' || battle_no || ':' || round_no || ':' || scorer_seat)::uuid END,
       CURRENT_TIMESTAMP - battle_no * interval '1 day' - (12 - round_no) * interval '10 minutes' + interval '8 minutes',
       response = 'UNFAIR'
FROM responses
ON CONFLICT (peer_score_id) DO NOTHING;

WITH outcomes(battle_no, outcome, raw_a, raw_b, strikes_a, strikes_b, penalty_a, penalty_b) AS (
    VALUES
        (1, 'ACCOUNT_A_WIN', 80, 60, 0, 0, 0, 0),
        (2, 'ACCOUNT_B_WIN', 55, 85, 0, 0, 0, 0),
        (3, 'DRAW', 70, 70, 0, 0, 0, 0),
        (4, 'DOUBLE_DISQUALIFICATION', 80, 80, 5, 5, 10, 10),
        (5, 'ACCOUNT_A_WIN', 90, 70, 0, 3, 0, 10),
        (6, 'ACCOUNT_B_WIN', 45, 75, 0, 0, 0, 0),
        (7, 'DRAW', 65, 65, 0, 0, 0, 0),
        (8, 'NO_CONTEST', 0, 0, 0, 0, 0, 0)
)
INSERT INTO minduel.battle_result (
    id, battle_id, outcome, finalised_at, rule_version,
    account_a_raw, account_b_raw, account_a_strikes, account_b_strikes,
    account_a_penalty, account_b_penalty, account_a_adjusted,
    account_b_adjusted, winner_account_id
)
SELECT md5('minduel-demo-history-result:' || battle_no)::uuid,
       md5('minduel-demo-history-battle:' || battle_no)::uuid,
       outcome,
       CURRENT_TIMESTAMP - battle_no * interval '1 day',
       'local-peer-scoring-v1',
       raw_a,
       raw_b,
       strikes_a,
       strikes_b,
       penalty_a,
       penalty_b,
       GREATEST(0, raw_a - penalty_a),
       GREATEST(0, raw_b - penalty_b),
       CASE outcome
           WHEN 'ACCOUNT_A_WIN' THEN reservation.account_a_id
           WHEN 'ACCOUNT_B_WIN' THEN reservation.account_b_id
       END
FROM outcomes
JOIN minduel.match_reservation reservation
  ON reservation.id = md5('minduel-demo-history-match:' || battle_no)::uuid
ON CONFLICT (battle_id) DO NOTHING;

WITH award_scenarios(battle_no, status) AS (
    VALUES (1, 'APPLIED'), (2, 'PENDING'), (5, 'HELD'), (6, 'REVERSED')
)
INSERT INTO minduel.experience_award (
    id, battle_id, account_id, amount, previous_total, new_total,
    status, rule_version, created_at, applied_at
)
SELECT md5('minduel-demo-history-award:' || scenario.battle_no)::uuid,
       result.battle_id,
       result.winner_account_id,
       CASE result.outcome WHEN 'ACCOUNT_A_WIN' THEN result.account_a_adjusted / 100.0
                           ELSE result.account_b_adjusted / 100.0 END,
       (10 * scenario.battle_no)::numeric,
       (10 * scenario.battle_no)::numeric
           + CASE result.outcome WHEN 'ACCOUNT_A_WIN' THEN result.account_a_adjusted / 100.0
                                 ELSE result.account_b_adjusted / 100.0 END,
       scenario.status,
       'local-progression-v1',
       result.finalised_at,
       CASE WHEN scenario.status IN ('APPLIED', 'REVERSED') THEN result.finalised_at + interval '1 second' END
FROM award_scenarios scenario
JOIN minduel.battle_result result
  ON result.battle_id = md5('minduel-demo-history-battle:' || scenario.battle_no)::uuid
ON CONFLICT (battle_id, account_id) DO NOTHING;

-- Four non-terminal scenarios make operational dashboards useful without
-- occupying either of the two documented playable acceptance identities.
WITH live_scenarios(scenario, left_ordinal, right_ordinal, state, current_round) AS (
    VALUES
        (1, 9, 10, 'CONNECTING_MEDIA', 0),
        (2, 11, 12, 'NEGOTIATING_COMPETITION', 0),
        (3, 13, 14, 'ACTIVE', 1),
        (4, 15, 16, 'RECOVERING', 3)
), pairs AS (
    SELECT *,
           LEAST(md5('minduel-demo-account:' || left_ordinal)::uuid,
                 md5('minduel-demo-account:' || right_ordinal)::uuid) AS account_a,
           GREATEST(md5('minduel-demo-account:' || left_ordinal)::uuid,
                    md5('minduel-demo-account:' || right_ordinal)::uuid) AS account_b,
           CASE WHEN left_ordinal <= 10 THEN 'en'::char(2) ELSE 'ar'::char(2) END AS language
    FROM live_scenarios
)
INSERT INTO minduel.match_reservation (
    id, account_a_id, account_b_id, mode, language, competition_version_id,
    algorithm_version, score_components, lease_version, reserved_at, expires_at,
    state, account_a_decision, account_b_decision
)
SELECT md5('minduel-demo-live-match:' || scenario)::uuid,
       account_a,
       account_b,
       CASE WHEN scenario = 2 THEN 'RANDOM' ELSE 'COMPETITION' END,
       language,
       CASE language
           WHEN 'en' THEN md5('minduel-local-competition-version:local-conversation-en:en')::uuid
           ELSE md5('minduel-local-competition-version:local-conversation-ar:ar')::uuid
       END,
       'demo-match-v1',
       jsonb_build_object('synthetic', true, 'liveScenario', scenario),
       1,
       CURRENT_TIMESTAMP - interval '15 minutes',
       CURRENT_TIMESTAMP + interval '7 days',
       'ACCEPTED',
       'ACCEPT',
       'ACCEPT'
FROM pairs
ON CONFLICT (id) DO NOTHING;

WITH live_scenarios(scenario, state, current_round, language) AS (
    VALUES
        (1, 'CONNECTING_MEDIA', 0, 'en'::char(2)),
        (2, 'NEGOTIATING_COMPETITION', 0, 'ar'::char(2)),
        (3, 'ACTIVE', 1, 'ar'::char(2)),
        (4, 'RECOVERING', 3, 'ar'::char(2))
)
INSERT INTO minduel.battle (
    id, match_reservation_id, language, competition_version_id, state,
    current_round, sequence, version, battle_rule_version,
    scoring_rule_version, progression_rule_version, created_at, started_at
)
SELECT md5('minduel-demo-live-battle:' || scenario)::uuid,
       md5('minduel-demo-live-match:' || scenario)::uuid,
       language,
       CASE language
           WHEN 'en' THEN md5('minduel-local-competition-version:local-conversation-en:en')::uuid
           ELSE md5('minduel-local-competition-version:local-conversation-ar:ar')::uuid
       END,
       state,
       current_round,
       20 + scenario,
       1,
       'local-battle-v1',
       'local-peer-scoring-v1',
       'local-progression-v1',
       CURRENT_TIMESTAMP - interval '15 minutes',
       CURRENT_TIMESTAMP - interval '14 minutes'
FROM live_scenarios
ON CONFLICT (id) DO NOTHING;

WITH seats AS (
    SELECT scenario, seat,
           CASE seat WHEN 'A' THEN reservation.account_a_id ELSE reservation.account_b_id END AS account_id
    FROM generate_series(1, 4) scenario
    JOIN minduel.match_reservation reservation
      ON reservation.id = md5('minduel-demo-live-match:' || scenario)::uuid
    CROSS JOIN (VALUES ('A'::char(1)), ('B'::char(1))) seat_values(seat)
)
INSERT INTO minduel.battle_participant (
    id, battle_id, account_id, seat, public_alias_snapshot, avatar_snapshot,
    connected, joined_at, left_at
)
SELECT md5('minduel-demo-live-participant:' || scenario || ':' || seat)::uuid,
       md5('minduel-demo-live-battle:' || scenario)::uuid,
       seats.account_id,
       seat,
       profile.alias,
       profile.avatar_id,
       scenario IN (3, 4),
       CURRENT_TIMESTAMP - interval '14 minutes',
       NULL
FROM seats
JOIN minduel.participant_profile profile ON profile.account_id = seats.account_id
ON CONFLICT (battle_id, seat) DO NOTHING;

WITH live_scenarios(scenario, language) AS (
    VALUES (3, 'ar'::char(2)), (4, 'ar'::char(2))
), questions AS (
    SELECT language, array_agg(id ORDER BY id) AS ids
    FROM (
        SELECT version.language, version.id,
               row_number() OVER (PARTITION BY version.language ORDER BY version.id) AS ordinal
        FROM minduel.question_version version
        WHERE version.lifecycle = 'ACTIVE'
    ) ranked
    WHERE ordinal <= 10
    GROUP BY language
)
INSERT INTO minduel.question_set (
    id, battle_id, competition_version_id, protected_seed_reference,
    selection_version, formula_version, question_version_ids, created_at
)
SELECT md5('minduel-demo-live-question-set:' || scenario)::uuid,
       md5('minduel-demo-live-battle:' || scenario)::uuid,
       md5('minduel-local-competition-version:local-conversation-ar:ar')::uuid,
       encode(digest('minduel-demo-live-question-set:' || scenario, 'sha256'), 'hex'),
       'demo-selection-v1',
       'demo-question-score-v1',
       questions.ids,
       CURRENT_TIMESTAMP - interval '12 minutes'
FROM live_scenarios
JOIN questions ON questions.language = live_scenarios.language
ON CONFLICT (battle_id) DO NOTHING;

INSERT INTO minduel.battle_aggregate_snapshot (
    battle_id, state_json, optimistic_version, updated_at
)
SELECT battle.id,
       jsonb_build_object(
           'synthetic', true,
           'scenario', 'live-demonstration',
           'state', battle.state,
           'round', battle.current_round
       ),
       battle.version,
       CURRENT_TIMESTAMP
FROM minduel.battle battle
WHERE battle.id::text IN (
    SELECT md5('minduel-demo-live-battle:' || g)::uuid::text FROM generate_series(1, 4) g
)
ON CONFLICT (battle_id) DO UPDATE SET
    state_json = EXCLUDED.state_json,
    optimistic_version = EXCLUDED.optimistic_version,
    updated_at = EXCLUDED.updated_at;

INSERT INTO minduel.battle_state_event (
    id, battle_id, sequence, event_type, payload_json, occurred_at, correlation_id
)
SELECT md5('minduel-demo-live-event:' || scenario)::uuid,
       md5('minduel-demo-live-battle:' || scenario)::uuid,
       20 + scenario,
       (ARRAY['MEDIA_GRANT_READY','COMPETITION_OPTIONS','ROUND_STARTED','STATE_SNAPSHOT'])[scenario],
       jsonb_build_object('synthetic', true, 'scenario', scenario),
       CURRENT_TIMESTAMP - (5 - scenario) * interval '1 minute',
       md5('minduel-demo-live-correlation:' || scenario)::uuid
FROM generate_series(1, 4) scenario
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.battle_deadline (
    id, battle_id, timeout_kind, round_number, fire_at, idempotency_key,
    cancelled, enqueued_at, created_at
)
SELECT md5('minduel-demo-live-deadline:' || scenario)::uuid,
       md5('minduel-demo-live-battle:' || scenario)::uuid,
       (ARRAY['MEDIA_CONNECTION','MATCH_ACCEPTANCE','ANSWER','DISCONNECT'])[scenario],
       CASE WHEN scenario <= 2 THEN 0 ELSE scenario - 2 END,
       CURRENT_TIMESTAMP + interval '7 days',
       'minduel-demo-live-deadline-' || scenario,
       false,
       NULL,
       CURRENT_TIMESTAMP
FROM generate_series(1, 4) scenario
ON CONFLICT (id) DO UPDATE SET
    fire_at = EXCLUDED.fire_at,
    cancelled = false,
    enqueued_at = NULL;

INSERT INTO minduel.media_room_binding (battle_id, room_name, created_at, closed_at)
SELECT md5('minduel-demo-live-battle:' || scenario)::uuid,
       'mr_' || md5('minduel-demo-live-room:' || scenario),
       CURRENT_TIMESTAMP - interval '12 minutes',
       NULL
FROM generate_series(1, 4) scenario
WHERE scenario IN (1, 3, 4)
ON CONFLICT (battle_id) DO UPDATE SET
    room_name = EXCLUDED.room_name,
    closed_at = NULL;

INSERT INTO minduel.media_participant_binding (
    battle_id, account_id, seat, participant_identity, created_at, revoked_at
)
SELECT participant.battle_id,
       participant.account_id,
       participant.seat,
       'mp_' || md5('minduel-demo-live-media:' || participant.battle_id || ':' || participant.account_id),
       CURRENT_TIMESTAMP - interval '11 minutes',
       NULL
FROM minduel.battle_participant participant
WHERE participant.battle_id::text IN (
    SELECT md5('minduel-demo-live-battle:' || g)::uuid::text
    FROM (VALUES (1), (3), (4)) scenarios(g)
)
ON CONFLICT (battle_id, account_id) DO UPDATE SET
    participant_identity = EXCLUDED.participant_identity,
    revoked_at = NULL;

-- Keep recent-match and exposure data inside their 30-day local retention
-- windows so recommendation and rematch behavior remains demonstrable.
INSERT INTO minduel.recent_pairing (battle_id, account_low, account_high, paired_at)
SELECT battle.id,
       (array_agg(participant.account_id ORDER BY participant.account_id))[1],
       (array_agg(participant.account_id ORDER BY participant.account_id))[2],
       GREATEST(battle.created_at, CURRENT_TIMESTAMP - interval '20 days')
FROM minduel.battle battle
JOIN minduel.battle_participant participant ON participant.battle_id = battle.id
GROUP BY battle.id, battle.created_at
HAVING count(*) = 2
ON CONFLICT (battle_id) DO UPDATE SET
    account_low = EXCLUDED.account_low,
    account_high = EXCLUDED.account_high,
    paired_at = EXCLUDED.paired_at;

INSERT INTO minduel.question_exposure (
    id, account_id, question_version_id, battle_id, exposed_at
)
SELECT md5('minduel-demo-question-exposure:' || participant.account_id || ':' || round.id)::uuid,
       participant.account_id,
       round.question_version_id,
       round.battle_id,
       CURRENT_TIMESTAMP - ((round.round_number % 10) + 1) * interval '1 day'
FROM minduel.battle_round round
JOIN minduel.battle_participant participant ON participant.battle_id = round.battle_id
WHERE round.battle_id::text IN (
    SELECT md5('minduel-demo-history-battle:' || g)::uuid::text FROM generate_series(1, 7) g
)
ON CONFLICT (account_id, question_version_id, battle_id) DO UPDATE SET
    exposed_at = EXCLUDED.exposed_at;

INSERT INTO minduel.local_seed_manifest (
    fixture_id, description, seed_version, seed_hash, applied_at
)
VALUES (
    'minduel-complete-demonstration-dataset-v1',
    'Twenty bilingual participant scenarios, twelve managed competition releases, ten managed question lifecycle records, eight complete battle histories, four live battle phases, and full logical-table coverage',
    'minduel-local-v2',
    '6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f',
    CURRENT_TIMESTAMP
)
ON CONFLICT (fixture_id) DO UPDATE SET
    description = EXCLUDED.description,
    seed_version = EXCLUDED.seed_version,
    seed_hash = EXCLUDED.seed_hash,
    applied_at = EXCLUDED.applied_at;

-- Fail the seed transaction if any logical table is empty. Child partitions
-- are excluded because the partitioned audit_event parent is the logical table.
DO $$
DECLARE
    table_record record;
    has_rows boolean;
    empty_tables text[] := ARRAY[]::text[];
BEGIN
    FOR table_record IN
        SELECT namespace.nspname AS schema_name, relation.relname AS table_name
        FROM pg_class relation
        JOIN pg_namespace namespace ON namespace.oid = relation.relnamespace
        WHERE namespace.nspname = 'minduel'
          AND relation.relkind IN ('r', 'p')
          AND NOT EXISTS (
              SELECT 1 FROM pg_inherits inheritance
              WHERE inheritance.inhrelid = relation.oid
          )
        ORDER BY relation.relname
    LOOP
        EXECUTE format(
            'SELECT EXISTS (SELECT 1 FROM %I.%I LIMIT 1)',
            table_record.schema_name,
            table_record.table_name
        ) INTO has_rows;
        IF NOT has_rows THEN
            empty_tables := array_append(empty_tables, table_record.table_name);
        END IF;
    END LOOP;

    IF cardinality(empty_tables) > 0 THEN
        RAISE EXCEPTION 'Complete demonstration seed left logical tables empty: %',
            array_to_string(empty_tables, ', ');
    END IF;
END
$$;

COMMIT;
