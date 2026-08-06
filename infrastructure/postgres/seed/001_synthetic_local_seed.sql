-- Deterministic synthetic/local content only. This script runs after Flyway and
-- is deliberately not part of production migration history.
BEGIN;

CREATE TABLE IF NOT EXISTS minduel.local_seed_manifest (
    fixture_id text PRIMARY KEY,
    description text NOT NULL,
    seed_version text NOT NULL DEFAULT 'minduel-local-v2',
    seed_hash char(64) NOT NULL DEFAULT '6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f',
    applied_at timestamptz NOT NULL DEFAULT '2026-01-01T00:00:00Z'
);

ALTER TABLE minduel.local_seed_manifest
    ADD COLUMN IF NOT EXISTS seed_version text NOT NULL DEFAULT 'minduel-local-v2',
    ADD COLUMN IF NOT EXISTS seed_hash char(64) NOT NULL
        DEFAULT '6a00c8d4e35b8774ca7257c81f6a92b10cd9ad01efa4fbe3dbc84d6be6aaae7f';

ALTER TABLE minduel.local_seed_manifest
    ALTER COLUMN applied_at SET DEFAULT '2026-01-01T00:00:00Z';

-- Local administrators are durable identities, not UI fixtures. Authentication is
-- represented by a synthetic OIDC issuer/subject; no password or token is stored.
CREATE TABLE IF NOT EXISTS minduel.local_admin_identity (
    id uuid PRIMARY KEY,
    issuer varchar(255) NOT NULL,
    subject varchar(255) NOT NULL,
    display_name varchar(120) NOT NULL,
    active boolean NOT NULL,
    created_at timestamptz NOT NULL,
    UNIQUE (issuer, subject)
);

CREATE TABLE IF NOT EXISTS minduel.local_admin_role (
    admin_identity_id uuid NOT NULL REFERENCES minduel.local_admin_identity(id) ON DELETE RESTRICT,
    role varchar(40) NOT NULL CHECK (role IN (
        'CONTENT_EDITOR', 'CONTENT_REVIEWER', 'MODERATOR', 'TRUST_SAFETY_LEAD',
        'PRIVACY_OPERATOR', 'SUPPORT_AGENT', 'SYSTEM_ADMINISTRATOR', 'SECURITY_AUDITOR'
    )),
    PRIMARY KEY (admin_identity_id, role)
);

WITH roles(role, ordinal) AS (
    VALUES
        ('CONTENT_EDITOR', 1), ('CONTENT_REVIEWER', 2), ('MODERATOR', 3),
        ('TRUST_SAFETY_LEAD', 4), ('PRIVACY_OPERATOR', 5), ('SUPPORT_AGENT', 6),
        ('SYSTEM_ADMINISTRATOR', 7), ('SECURITY_AUDITOR', 8)
)
INSERT INTO minduel.local_admin_identity (id, issuer, subject, display_name, active, created_at)
SELECT
    md5('minduel-local-admin:' || role)::uuid,
    'https://auth.minduel.local/admin',
    'local-' || lower(replace(role, '_', '-')),
    'Local ' || initcap(replace(role, '_', ' ')),
    true,
    '2026-01-01T00:00:00Z'
FROM roles
ON CONFLICT (id) DO UPDATE SET
    display_name = EXCLUDED.display_name;

WITH roles(role) AS (
    VALUES
        ('CONTENT_EDITOR'), ('CONTENT_REVIEWER'), ('MODERATOR'), ('TRUST_SAFETY_LEAD'),
        ('PRIVACY_OPERATOR'), ('SUPPORT_AGENT'), ('SYSTEM_ADMINISTRATOR'), ('SECURITY_AUDITOR')
)
INSERT INTO minduel.local_admin_role (admin_identity_id, role)
SELECT md5('minduel-local-admin:' || role)::uuid, role FROM roles
ON CONFLICT DO NOTHING;

-- Separate synthetic governance actors preserve author/approver separation.
INSERT INTO minduel.account (id, status, created_at, updated_at)
VALUES
    ('00000000-0000-4000-8000-000000000001', 'ACTIVE', '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('00000000-0000-4000-8000-000000000002', 'ACTIVE', '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')
ON CONFLICT (id) DO NOTHING;

-- Current mandatory policies plus the granular optional consent documents.
WITH policies(policy_type, version) AS (
    VALUES
        ('TERMS', 'local-1.0.0'),
        ('PRIVACY', 'local-1.0.0'),
        ('COMMUNITY_RULES', 'local-1.0.0'),
        ('PROFILING', 'local-1.0.0'),
        ('MATCHING_USE', 'local-1.0.0'),
        ('OPTIONAL_ANALYTICS', 'local-1.0.0'),
        ('MARKETING', 'local-1.0.0')
)
INSERT INTO minduel.policy_document (
    id, policy_type, version, lifecycle, published_at, effective_at,
    content_hash, created_by, approved_by
)
SELECT
    md5('minduel-local-policy:' || policy_type || ':' || version)::uuid,
    policy_type,
    version,
    'PUBLISHED',
    '2026-01-01T00:00:00Z',
    '2026-01-01T00:00:00Z',
    encode(digest('minduel-local-policy:' || policy_type || ':' || version, 'sha256'), 'hex'),
    '00000000-0000-4000-8000-000000000001'::uuid,
    '00000000-0000-4000-8000-000000000002'::uuid
FROM policies
ON CONFLICT (policy_type, version) DO NOTHING;

WITH localisations(policy_type, language, title, body) AS (
    VALUES
        ('TERMS', 'en', 'Minduel Local Terms', 'Synthetic local terms for testing acceptance, withdrawal, and version enforcement.'),
        ('TERMS', 'ar', 'شروط مايندول المحلية', 'شروط محلية اصطناعية لاختبار القبول والسحب وفرض الإصدار.'),
        ('PRIVACY', 'en', 'Minduel Local Privacy Notice', 'Synthetic local privacy notice describing test-only data processing and deletion.'),
        ('PRIVACY', 'ar', 'إشعار خصوصية مايندول المحلي', 'إشعار خصوصية محلي اصطناعي يصف معالجة بيانات الاختبار والحذف.'),
        ('COMMUNITY_RULES', 'en', 'Minduel Local Community Rules', 'Synthetic rules requiring respectful discussion, fair scoring, and safe reporting.'),
        ('COMMUNITY_RULES', 'ar', 'قواعد مجتمع مايندول المحلية', 'قواعد اصطناعية تتطلب نقاشاً محترماً وتقييماً عادلاً وإبلاغاً آمناً.'),
        ('PROFILING', 'en', 'Local Assessment Profiling Consent', 'Optional synthetic consent for producing a non-diagnostic affinity profile.'),
        ('PROFILING', 'ar', 'موافقة التنميط للتقييم المحلي', 'موافقة اصطناعية اختيارية لإنتاج ملف تقارب غير تشخيصي.'),
        ('MATCHING_USE', 'en', 'Local Matching Use Consent', 'Optional synthetic consent for using affinity data in local matching.'),
        ('MATCHING_USE', 'ar', 'موافقة استخدام المطابقة المحلية', 'موافقة اصطناعية اختيارية لاستخدام بيانات التقارب في المطابقة المحلية.'),
        ('OPTIONAL_ANALYTICS', 'en', 'Local Optional Analytics Consent', 'Optional synthetic consent for local product analytics.'),
        ('OPTIONAL_ANALYTICS', 'ar', 'موافقة التحليلات الاختيارية المحلية', 'موافقة اصطناعية اختيارية لتحليلات المنتج المحلية.'),
        ('MARKETING', 'en', 'Local Marketing Consent', 'Optional synthetic marketing consent, disabled unless explicitly accepted.'),
        ('MARKETING', 'ar', 'موافقة التسويق المحلية', 'موافقة تسويق اصطناعية اختيارية تظل معطلة ما لم يتم قبولها صراحةً.')
)
INSERT INTO minduel.policy_localisation (
    id, policy_document_id, language, title, body, body_hash
)
SELECT
    md5('minduel-local-policy-localisation:' || localisation.policy_type || ':' || localisation.language)::uuid,
    document.id,
    localisation.language,
    localisation.title,
    localisation.body,
    encode(digest(localisation.body, 'sha256'), 'hex')
FROM localisations localisation
JOIN minduel.policy_document document
  ON document.policy_type = localisation.policy_type
 AND document.version = 'local-1.0.0'
ON CONFLICT (policy_document_id, language) DO NOTHING;

-- Curated assets are bundled in Android feature-profile/drawable-nodpi. Their
-- reviewed SHA-256 values bind database catalogue rows to the actual client files.
WITH curated(asset_key, content_hash, avatar_number) AS (
    VALUES
        ('profile_avatar_a01', 'acd164b64320f2692b36d26ffd8c1bc7f218f765fdb57ca829d8fcb76d45b09a', 1),
        ('profile_avatar_a02', 'ce7c335c8bb426b96e2f199947f86f2bed0a9970a0781a53b038deb765eff9bd', 2),
        ('profile_avatar_a03', '4e5e820185223883b60aff97e72b5329b00ba776d26f61baa6e3981490394750', 3),
        ('profile_avatar_a04', '76370dbc11eff8ab7345a520431ea53a88886b03ba39d9b7869f2b046a565cb7', 4),
        ('profile_avatar_a05', 'c85eb3bad46a0d5f3dc3b8dd84f1c86691f7f86a298718ee2f3a526f435f5a82', 5),
        ('profile_avatar_a06', 'e0da0383f26d26fa68f23a68e52470c8a36263464d163538a30861ecfbfe1f27', 6)
)
INSERT INTO minduel.avatar (
    id, version, asset_key, alt_en, alt_ar, lifecycle, licence_ref, content_hash
)
SELECT
    md5('minduel-local-avatar:' || asset_key)::uuid,
    1,
    asset_key,
    'Synthetic local avatar ' || avatar_number,
    'صورة رمزية محلية اصطناعية ' || avatar_number,
    'ACTIVE',
    'bundled-minduel-local-review',
    content_hash
FROM curated
ON CONFLICT (id) DO NOTHING;

-- Reference data mirrors AliasValidator categories; enforcement remains in application code.
CREATE TABLE IF NOT EXISTS minduel.local_alias_validation_reference (
    term text NOT NULL,
    match_scope text NOT NULL CHECK (match_scope IN ('EXACT', 'TOKEN')),
    reason text NOT NULL,
    PRIMARY KEY (term, match_scope)
);

INSERT INTO minduel.local_alias_validation_reference (term, match_scope, reason)
VALUES
    ('admin', 'EXACT', 'reserved platform identity'),
    ('moderator', 'EXACT', 'reserved platform identity'),
    ('minduel', 'EXACT', 'reserved product identity'),
    ('official', 'EXACT', 'reserved platform identity'),
    ('support', 'EXACT', 'reserved platform identity'),
    ('staff', 'EXACT', 'reserved platform identity'),
    ('system', 'EXACT', 'reserved platform identity'),
    ('null', 'EXACT', 'reserved technical token'),
    ('undefined', 'EXACT', 'reserved technical token'),
    ('admin', 'TOKEN', 'reserved platform identity'),
    ('moderator', 'TOKEN', 'reserved platform identity'),
    ('official', 'TOKEN', 'reserved platform identity'),
    ('support', 'TOKEN', 'reserved platform identity'),
    ('staff', 'TOKEN', 'reserved platform identity'),
    ('system', 'TOKEN', 'reserved platform identity')
ON CONFLICT (term, match_scope) DO UPDATE SET reason = EXCLUDED.reason;

-- The local ACP-1 pack has independent reviewed EN/AR versions with paired stable
-- keys, deterministic item IDs, reverse keys, quality values and 32 weights/item.
INSERT INTO minduel.affinity_dimension (
    id, stable_key, group_key, low_pole_key, high_pole_key, version
)
SELECT
    dimension_id,
    'affinity_dimension_' || lpad(dimension_id::text, 2, '0'),
    'local_acp1',
    'affinity.dimension.' || lpad(dimension_id::text, 2, '0') || '.low',
    'affinity.dimension.' || lpad(dimension_id::text, 2, '0') || '.high',
    1
FROM generate_series(1, 32) dimension_id
ON CONFLICT (id) DO NOTHING;

WITH versions(language, semantic_version) AS (
    VALUES ('en', 'local-acp1-en-1.0.0'), ('ar', 'local-acp1-ar-1.0.0')
)
INSERT INTO minduel.assessment_version (
    id, semantic_version, lifecycle, expected_items, algorithm_version,
    content_hash, approved_by, published_at, created_at, language
)
SELECT
    md5('minduel-local-assessment:' || semantic_version)::uuid,
    semantic_version,
    'DRAFT',
    100,
    'acp1-local-v1',
    encode(digest('minduel-local-assessment:' || semantic_version, 'sha256'), 'hex'),
    NULL,
    NULL,
    '2026-01-01T00:00:00Z',
    language
FROM versions
ON CONFLICT (semantic_version) DO NOTHING;

WITH versions AS (
    SELECT id, semantic_version, language
      FROM minduel.assessment_version
     WHERE semantic_version IN ('local-acp1-en-1.0.0', 'local-acp1-ar-1.0.0')
)
INSERT INTO minduel.assessment_item (
    id, assessment_version_id, stable_key, ordinal, reverse_key, item_quality, lifecycle
)
SELECT
    md5('minduel-local-item:' || version.semantic_version || ':' || ordinal)::uuid,
    version.id,
    'ACP1-' || lpad(ordinal::text, 3, '0'),
    ordinal,
    (ordinal % 2 = 0),
    (0.80 + ((ordinal % 15)::numeric / 100))::numeric(6,5),
    'ACTIVE'
FROM versions version
CROSS JOIN generate_series(1, 100) ordinal
ON CONFLICT (assessment_version_id, ordinal) DO NOTHING;

WITH rendered AS (
    SELECT
        item.id AS assessment_item_id,
        version.language,
        CASE version.language
            WHEN 'en' THEN 'For local testing, I prefer option A for affinity item ' || item.ordinal || '.'
            ELSE 'للاختبار المحلي، أفضل الخيار أ لبند التقارب ' || item.ordinal || '.'
        END AS wording,
        CASE version.language WHEN 'en' THEN 'Option A' ELSE 'الخيار أ' END AS option_a,
        CASE version.language WHEN 'en' THEN 'Option B' ELSE 'الخيار ب' END AS option_b
    FROM minduel.assessment_item item
    JOIN minduel.assessment_version version ON version.id = item.assessment_version_id
    WHERE version.semantic_version IN ('local-acp1-en-1.0.0', 'local-acp1-ar-1.0.0')
)
INSERT INTO minduel.assessment_item_localisation (
    id, assessment_item_id, language, wording, option_a, option_b, wording_hash, reviewed_by
)
SELECT
    md5('minduel-local-item-localisation:' || assessment_item_id || ':' || language)::uuid,
    assessment_item_id,
    language,
    wording,
    option_a,
    option_b,
    encode(digest(wording, 'sha256'), 'hex'),
    '00000000-0000-4000-8000-000000000002'::uuid
FROM rendered
ON CONFLICT (assessment_item_id, language) DO NOTHING;

INSERT INTO minduel.item_weight (assessment_item_id, dimension_id, weight)
SELECT
    item.id,
    dimension.id,
    CASE
        WHEN dimension.id = ((item.ordinal - 1) % 32) + 1
            THEN CASE WHEN item.reverse_key THEN -1.0 ELSE 1.0 END
        ELSE 0.0
    END
FROM minduel.assessment_item item
JOIN minduel.assessment_version version ON version.id = item.assessment_version_id
CROSS JOIN minduel.affinity_dimension dimension
WHERE version.semantic_version IN ('local-acp1-en-1.0.0', 'local-acp1-ar-1.0.0')
  AND version.lifecycle <> 'ACTIVE'
ON CONFLICT (assessment_item_id, dimension_id) DO UPDATE SET weight = EXCLUDED.weight;

WITH versions AS (
    SELECT id, semantic_version
      FROM minduel.assessment_version
     WHERE semantic_version IN ('local-acp1-en-1.0.0', 'local-acp1-ar-1.0.0')
), pair_ordinals AS (
    SELECT first_ordinal, first_ordinal + 1 AS second_ordinal
      FROM generate_series(1, 19, 2) first_ordinal
)
INSERT INTO minduel.consistency_pair (
    id, assessment_version_id, first_item_id, second_item_id, relation, weight
)
SELECT
    md5('minduel-local-consistency:' || version.semantic_version || ':' || pair.first_ordinal)::uuid,
    version.id,
    first_item.id,
    second_item.id,
    'OPPOSED',
    0.80000
FROM versions version
CROSS JOIN pair_ordinals pair
JOIN minduel.assessment_item first_item
  ON first_item.assessment_version_id = version.id
 AND first_item.ordinal = pair.first_ordinal
JOIN minduel.assessment_item second_item
  ON second_item.assessment_version_id = version.id
 AND second_item.ordinal = pair.second_ordinal
ON CONFLICT (assessment_version_id, first_item_id, second_item_id) DO NOTHING;

-- Activate only a structurally complete pack. The migration trigger independently
-- verifies that every item has exactly 32 weights.
UPDATE minduel.assessment_version version
   SET lifecycle = 'ACTIVE',
       approved_by = '00000000-0000-4000-8000-000000000002'::uuid,
       published_at = '2026-01-02T00:00:00Z'
 WHERE version.semantic_version IN ('local-acp1-en-1.0.0', 'local-acp1-ar-1.0.0')
   AND version.lifecycle <> 'ACTIVE'
   AND 100 = (
       SELECT count(*) FROM minduel.assessment_item item
        WHERE item.assessment_version_id = version.id
   )
   AND 100 = (
       SELECT count(*) FROM minduel.assessment_item item
       JOIN minduel.assessment_item_localisation localisation
         ON localisation.assessment_item_id = item.id
        AND localisation.language = version.language
        WHERE item.assessment_version_id = version.id
   )
   AND 3200 = (
       SELECT count(*) FROM minduel.assessment_item item
       JOIN minduel.item_weight weight ON weight.assessment_item_id = item.id
        WHERE item.assessment_version_id = version.id
   );

INSERT INTO minduel.local_seed_manifest (fixture_id, description)
VALUES
    ('minduel-local-policies-v1', 'Seven versioned synthetic policy/consent documents in English and Arabic'),
    ('minduel-local-avatars-v1', 'Six curated synthetic local avatar references'),
    ('minduel-local-alias-reference-v1', 'AliasValidator reserved exact/token reference values'),
    ('minduel-local-acp1-v1', 'Paired EN/AR synthetic 100-item ACP-1 packs with 32 weights per item')
ON CONFLICT (fixture_id) DO UPDATE
SET description = EXCLUDED.description,
    seed_version = EXCLUDED.seed_version,
    seed_hash = EXCLUDED.seed_hash,
    applied_at = '2026-01-01T00:00:00Z';

COMMIT;
