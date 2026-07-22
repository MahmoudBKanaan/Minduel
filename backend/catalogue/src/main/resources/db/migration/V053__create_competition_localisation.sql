CREATE OR REPLACE FUNCTION minduel.jsonb_string_array_with_limits(
    values_to_check jsonb, maximum_items int, maximum_length int)
RETURNS boolean
LANGUAGE plpgsql
IMMUTABLE
STRICT
AS $$
DECLARE
    candidate jsonb;
BEGIN
    IF jsonb_typeof(values_to_check) <> 'array'
            OR jsonb_array_length(values_to_check) > maximum_items THEN
        RETURN false;
    END IF;
    FOR candidate IN SELECT value FROM jsonb_array_elements(values_to_check) AS element(value) LOOP
        IF jsonb_typeof(candidate) <> 'string'
                OR char_length(candidate #>> '{}') > maximum_length THEN
            RETURN false;
        END IF;
    END LOOP;
    RETURN true;
END;
$$;

CREATE TABLE minduel.competition_localisation (
    competition_version_id uuid PRIMARY KEY,
    title varchar(200) NOT NULL,
    description text NOT NULL,
    examples jsonb NOT NULL DEFAULT '[]'::jsonb,
    warnings jsonb NOT NULL DEFAULT '[]'::jsonb,
    search_document tsvector GENERATED ALWAYS AS (
        to_tsvector('simple', title || ' ' || description)
    ) STORED,
    CONSTRAINT fk_competition_localisation_version
        FOREIGN KEY (competition_version_id) REFERENCES minduel.competition_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_competition_localisation_title_length
        CHECK (char_length(btrim(title)) BETWEEN 1 AND 200),
    CONSTRAINT ck_competition_localisation_description_length
        CHECK (char_length(btrim(description)) BETWEEN 1 AND 5000),
    CONSTRAINT ck_competition_localisation_examples
        CHECK (minduel.jsonb_string_array_with_limits(examples, 10, 500)),
    CONSTRAINT ck_competition_localisation_warnings
        CHECK (minduel.jsonb_string_array_with_limits(warnings, 20, 500))
);

CREATE INDEX idx_competition_localisation_search
    ON minduel.competition_localisation USING GIN (search_document);

COMMENT ON TABLE minduel.competition_localisation IS
    'Participant-facing competition title, description, examples and warnings for one language-specific version.';
