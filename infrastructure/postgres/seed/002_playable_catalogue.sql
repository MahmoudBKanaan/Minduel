-- Deterministic bilingual catalogue: two independently governed active releases,
-- each with twelve active questions so a ten-round battle never repeats a question.
BEGIN;

WITH competitions(stable_key) AS (
    VALUES ('local-conversation-en'), ('local-conversation-ar')
)
INSERT INTO minduel.competition (id, stable_key, created_at)
SELECT md5('minduel-local-competition:' || stable_key)::uuid, stable_key, '2026-01-01T00:00:00Z'
FROM competitions
ON CONFLICT (stable_key) DO NOTHING;

WITH releases(stable_key, language, difficulty, safety_class) AS (
    VALUES
        ('local-conversation-en', 'en', 'FOUNDATIONAL', 'GENERAL_AUDIENCE'),
        ('local-conversation-ar', 'ar', 'FOUNDATIONAL', 'GENERAL_AUDIENCE')
)
INSERT INTO minduel.competition_version (
    id, competition_id, version, language, lifecycle, difficulty, duration_minutes,
    safety_class, content_hash, author_id, approver_id, activated_at
)
SELECT
    md5('minduel-local-competition-version:' || stable_key || ':' || language)::uuid,
    md5('minduel-local-competition:' || stable_key)::uuid,
    1, language, 'DRAFT', difficulty, 20, safety_class,
    encode(digest('minduel-local-competition-version:' || stable_key || ':' || language, 'sha256'), 'hex'),
    '00000000-0000-4000-8000-000000000001'::uuid,
    NULL, NULL
FROM releases
ON CONFLICT (competition_id, version, language) DO NOTHING;

WITH releases(stable_key, language, title, description, example) AS (
    VALUES
        ('local-conversation-en', 'en', 'Everyday Perspectives',
         'Synthetic local prompts for respectful ten-round English conversation.',
         'Explain a preference and one reason for it.'),
        ('local-conversation-ar', 'ar', 'وجهات نظر يومية',
         'أسئلة محلية اصطناعية لمحادثة عربية محترمة من عشر جولات.',
         'اشرح تفضيلاً وسبباً واحداً له.')
)
INSERT INTO minduel.competition_localisation (
    competition_version_id, title, description, examples, warnings
)
SELECT
    md5('minduel-local-competition-version:' || stable_key || ':' || language)::uuid,
    title, description, jsonb_build_array(example),
    CASE language WHEN 'en' THEN '["Keep examples non-identifying and respectful"]'::jsonb
                  ELSE '["حافظ على الأمثلة غير معرّفة بالهوية ومحترمة"]'::jsonb END
FROM releases
ON CONFLICT (competition_version_id) DO NOTHING;

WITH releases(stable_key, language, offset_value) AS (
    VALUES ('local-conversation-en', 'en', 0), ('local-conversation-ar', 'ar', 1)
), vectors AS (
    SELECT stable_key, language,
           ('[' || string_agg(
               CASE WHEN dimension_id = 1 + offset_value THEN '0.75' ELSE '0.0' END,
               ',' ORDER BY dimension_id) || ']')::vector AS values
    FROM releases CROSS JOIN generate_series(1, 32) dimension_id
    GROUP BY stable_key, language, offset_value
)
INSERT INTO minduel.competition_vector (competition_version_id, values, algorithm_version)
SELECT md5('minduel-local-competition-version:' || stable_key || ':' || language)::uuid,
       values, 'local-affinity-v1'
FROM vectors
WHERE EXISTS (
    SELECT 1 FROM minduel.competition_version version
    WHERE version.id = md5('minduel-local-competition-version:' || stable_key || ':' || language)::uuid
      AND version.lifecycle <> 'ACTIVE'
)
ON CONFLICT (competition_version_id) DO NOTHING;

WITH questions(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'), ('ar')) languages(language)
    CROSS JOIN generate_series(1, 12) ordinal
)
INSERT INTO minduel.question (id, stable_key, created_at)
SELECT
    md5('minduel-local-question:' || language || ':' || ordinal)::uuid,
    'local-' || language || '-question-' || lpad(ordinal::text, 2, '0'),
    '2026-01-01T00:00:00Z'
FROM questions
ON CONFLICT (stable_key) DO NOTHING;

WITH questions(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'), ('ar')) languages(language)
    CROSS JOIN generate_series(1, 12) ordinal
)
INSERT INTO minduel.question_version (
    id, question_id, version, language, lifecycle, difficulty, safety_class,
    scoring_guidance, source_ref, licence_ref, content_hash,
    author_id, approver_id, activated_at
)
SELECT
    md5('minduel-local-question-version:' || language || ':' || ordinal)::uuid,
    md5('minduel-local-question:' || language || ':' || ordinal)::uuid,
    1, language, 'DRAFT', 'FOUNDATIONAL', 'GENERAL_AUDIENCE',
    CASE language
        WHEN 'en' THEN 'Score clarity, relevance, and respectful reasoning from 0 to 10; never score viewpoint agreement.'
        ELSE 'قيّم الوضوح والصلة والاستدلال المحترم من 0 إلى 10؛ ولا تقيّم الاتفاق مع الرأي.'
    END,
    'synthetic-local-catalogue-v1', 'CC0-1.0-synthetic-local',
    encode(digest('minduel-local-question-version:' || language || ':' || ordinal, 'sha256'), 'hex'),
    '00000000-0000-4000-8000-000000000001'::uuid,
    NULL, NULL
FROM questions
ON CONFLICT (question_id, version, language) DO NOTHING;

WITH questions(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'), ('ar')) languages(language)
    CROSS JOIN generate_series(1, 12) ordinal
)
INSERT INTO minduel.question_localisation (question_version_id, wording, explanation, tags)
SELECT
    md5('minduel-local-question-version:' || language || ':' || ordinal)::uuid,
    CASE language
        WHEN 'en' THEN 'Which everyday habit would you teach a friend, and why? Local prompt ' || ordinal || '.'
        ELSE 'ما العادة اليومية التي تود تعليمها لصديق، ولماذا؟ السؤال المحلي ' || ordinal || '؟'
    END,
    CASE language
        WHEN 'en' THEN 'Give one concrete example without sharing private information.'
        ELSE 'قدّم مثالاً عملياً واحداً دون مشاركة معلومات خاصة.'
    END,
    jsonb_build_array('local', 'conversation', 'round-' || ordinal)
FROM questions
ON CONFLICT (question_version_id) DO NOTHING;

WITH questions(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'), ('ar')) languages(language)
    CROSS JOIN generate_series(1, 12) ordinal
), targets AS (
    SELECT language, ordinal,
           ('[' || string_agg(
               CASE WHEN dimension_id = 1 + ((ordinal - 1) % 32) THEN '0.60' ELSE '0.0' END,
               ',' ORDER BY dimension_id) || ']')::vector AS values
    FROM questions CROSS JOIN generate_series(1, 32) dimension_id
    GROUP BY language, ordinal
)
INSERT INTO minduel.question_affinity_target (
    question_version_id, values, neutral, algorithm_version
)
SELECT md5('minduel-local-question-version:' || language || ':' || ordinal)::uuid,
       values, false, 'local-affinity-v1'
FROM targets
ON CONFLICT (question_version_id) DO NOTHING;

WITH questions(language, ordinal) AS (
    SELECT language, ordinal
    FROM (VALUES ('en'), ('ar')) languages(language)
    CROSS JOIN generate_series(1, 12) ordinal
)
INSERT INTO minduel.competition_question (
    competition_version_id, question_version_id, weight
)
SELECT
    md5('minduel-local-competition-version:local-conversation-' || language || ':' || language)::uuid,
    md5('minduel-local-question-version:' || language || ':' || ordinal)::uuid,
    1.00000
FROM questions
ON CONFLICT (competition_version_id, question_version_id) DO NOTHING;

UPDATE minduel.question_version
SET lifecycle = 'ACTIVE',
    approver_id = '00000000-0000-4000-8000-000000000002'::uuid,
    activated_at = '2026-01-02T00:00:00Z'
WHERE source_ref = 'synthetic-local-catalogue-v1'
  AND lifecycle <> 'ACTIVE';

UPDATE minduel.competition_version version
SET lifecycle = 'ACTIVE',
    approver_id = '00000000-0000-4000-8000-000000000002'::uuid,
    activated_at = '2026-01-02T00:00:00Z'
WHERE version.id IN (
    md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
    md5('minduel-local-competition-version:local-conversation-ar:ar')::uuid
)
AND version.lifecycle <> 'ACTIVE'
AND EXISTS (SELECT 1 FROM minduel.competition_vector vector WHERE vector.competition_version_id = version.id)
AND 12 = (
    SELECT count(*) FROM minduel.competition_question membership
    JOIN minduel.question_version question ON question.id = membership.question_version_id
    WHERE membership.competition_version_id = version.id AND question.lifecycle = 'ACTIVE'
);

INSERT INTO minduel.local_seed_manifest (fixture_id, description)
VALUES ('minduel-local-catalogue-v1',
        'Two active EN/AR competitions with twelve approved, safety-classified, vector-targeted questions each')
ON CONFLICT (fixture_id) DO UPDATE SET
    description = EXCLUDED.description,
    seed_version = EXCLUDED.seed_version,
    seed_hash = EXCLUDED.seed_hash,
    applied_at = '2026-01-01T00:00:00Z';

COMMIT;
