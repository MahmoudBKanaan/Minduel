CREATE OR REPLACE FUNCTION minduel.numeric_array_between(
    values_to_check numeric[], minimum_value numeric, maximum_value numeric)
RETURNS boolean
LANGUAGE plpgsql
IMMUTABLE
STRICT
AS $$
DECLARE
    candidate numeric;
BEGIN
    FOREACH candidate IN ARRAY values_to_check LOOP
        IF candidate IS NULL OR candidate < minimum_value OR candidate > maximum_value THEN
            RETURN false;
        END IF;
    END LOOP;
    RETURN true;
END;
$$;

CREATE OR REPLACE FUNCTION minduel.vector_between(
    values_to_check vector, minimum_value real, maximum_value real)
RETURNS boolean
LANGUAGE plpgsql
IMMUTABLE
STRICT
AS $$
DECLARE
    candidate real;
BEGIN
    FOREACH candidate IN ARRAY values_to_check::real[] LOOP
        IF candidate < minimum_value OR candidate > maximum_value THEN
            RETURN false;
        END IF;
    END LOOP;
    RETURN true;
END;
$$;

CREATE TABLE minduel.affinity_vector (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    assessment_version_id uuid NOT NULL,
    vector_version varchar(40) NOT NULL,
    algorithm_version varchar(40) NOT NULL,
    values vector(32) NOT NULL,
    confidence_values numeric(8,6)[] NOT NULL,
    quality_flags jsonb NOT NULL DEFAULT '{}'::jsonb,
    matching_enabled boolean NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    superseded_at timestamptz NULL,
    CONSTRAINT fk_affinity_vector_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_affinity_vector_assessment_version
        FOREIGN KEY (assessment_version_id) REFERENCES minduel.assessment_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_affinity_vector_vector_version_not_blank CHECK (length(btrim(vector_version)) > 0),
    CONSTRAINT ck_affinity_vector_algorithm_version_not_blank
        CHECK (length(btrim(algorithm_version)) > 0),
    CONSTRAINT ck_affinity_vector_dimensions CHECK (vector_dims(values) = 32),
    CONSTRAINT ck_affinity_vector_value_range CHECK (minduel.vector_between(values, -1, 1)),
    CONSTRAINT ck_affinity_vector_confidence_length
        CHECK (cardinality(confidence_values) = 32),
    CONSTRAINT ck_affinity_vector_confidence_range
        CHECK (minduel.numeric_array_between(confidence_values, 0, 1)),
    CONSTRAINT ck_affinity_vector_quality_flags_object
        CHECK (jsonb_typeof(quality_flags) = 'object'),
    CONSTRAINT ck_affinity_vector_superseded_after_created
        CHECK (superseded_at IS NULL OR superseded_at >= created_at)
);

CREATE UNIQUE INDEX uq_affinity_vector_current_account
    ON minduel.affinity_vector (account_id)
    WHERE superseded_at IS NULL;

CREATE INDEX idx_affinity_vector_account_created
    ON minduel.affinity_vector (account_id, created_at DESC);

CREATE INDEX idx_affinity_vector_matching_current
    ON minduel.affinity_vector (matching_enabled, created_at DESC)
    WHERE superseded_at IS NULL;

COMMENT ON TABLE minduel.affinity_vector IS
    'Restricted 32-dimensional conversational-affinity representation; never a diagnosis.';
