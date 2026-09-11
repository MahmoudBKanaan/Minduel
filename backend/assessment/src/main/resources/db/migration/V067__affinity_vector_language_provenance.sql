-- Ticket 2328: persist assessment language + calibration version that produced the vector.
-- Numeric vector remains language-neutral; provenance is mandatory metadata.

ALTER TABLE minduel.affinity_vector
    ADD COLUMN IF NOT EXISTS assessment_language char(2);

ALTER TABLE minduel.affinity_vector
    ADD COLUMN IF NOT EXISTS calibration_version varchar(40);

UPDATE minduel.affinity_vector
   SET assessment_language = COALESCE(
           assessment_language,
           NULLIF(quality_flags ->> 'assessmentLanguage', ''),
           'en'),
       calibration_version = COALESCE(
           calibration_version,
           NULLIF(quality_flags ->> 'calibrationVersion', ''),
           algorithm_version)
 WHERE assessment_language IS NULL OR calibration_version IS NULL;

ALTER TABLE minduel.affinity_vector
    ALTER COLUMN assessment_language SET NOT NULL;

ALTER TABLE minduel.affinity_vector
    ALTER COLUMN calibration_version SET NOT NULL;

ALTER TABLE minduel.affinity_vector
    DROP CONSTRAINT IF EXISTS ck_affinity_vector_assessment_language;

ALTER TABLE minduel.affinity_vector
    ADD CONSTRAINT ck_affinity_vector_assessment_language
        CHECK (assessment_language IN ('en', 'ar'));

ALTER TABLE minduel.affinity_vector
    DROP CONSTRAINT IF EXISTS ck_affinity_vector_calibration_version_not_blank;

ALTER TABLE minduel.affinity_vector
    ADD CONSTRAINT ck_affinity_vector_calibration_version_not_blank
        CHECK (length(btrim(calibration_version)) BETWEEN 1 AND 40);

COMMENT ON COLUMN minduel.affinity_vector.assessment_language IS
    'Language of the assessment version that produced this vector (en|ar). Vector math is language-neutral.';

COMMENT ON COLUMN minduel.affinity_vector.calibration_version IS
    'Calibration / algorithm calibration label used when computing values; independent of UI language.';

CREATE INDEX IF NOT EXISTS idx_affinity_vector_language_matching
    ON minduel.affinity_vector (assessment_language, matching_enabled)
    WHERE superseded_at IS NULL;
