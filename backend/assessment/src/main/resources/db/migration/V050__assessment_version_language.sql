-- Ticket 2326: immutable language code on assessment_version (en|ar).
-- Language-specific assessment packs; Arabic is an independent reviewed version (ticket 2329).

ALTER TABLE minduel.assessment_version
    ADD COLUMN IF NOT EXISTS language char(2);

-- Existing rows: treat legacy bilingual packs as English primary until language-scoped packs are imported.
UPDATE minduel.assessment_version
   SET language = 'en'
 WHERE language IS NULL;

ALTER TABLE minduel.assessment_version
    ALTER COLUMN language SET NOT NULL;

ALTER TABLE minduel.assessment_version
    DROP CONSTRAINT IF EXISTS ck_assessment_version_language;

ALTER TABLE minduel.assessment_version
    ADD CONSTRAINT ck_assessment_version_language CHECK (language IN ('en', 'ar'));

-- Language is immutable for a version identity (updates should create a new semantic version).
COMMENT ON COLUMN minduel.assessment_version.language IS
    'Immutable content language for this assessment version (en|ar). Not a device locale. '
    'Arabic wording is an independently reviewed version, not runtime MT (KB D-004 / D-023).';

CREATE INDEX IF NOT EXISTS idx_assessment_version_language_lifecycle
    ON minduel.assessment_version (language, lifecycle, published_at DESC);
