CREATE TABLE minduel.question_localisation (
    question_version_id uuid PRIMARY KEY,
    wording text NOT NULL,
    explanation text NULL,
    tags jsonb NOT NULL DEFAULT '[]'::jsonb,
    CONSTRAINT fk_question_localisation_version
        FOREIGN KEY (question_version_id) REFERENCES minduel.question_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_question_localisation_wording_nonempty CHECK (length(btrim(wording)) > 0),
    CONSTRAINT ck_question_localisation_tags_array CHECK (jsonb_typeof(tags) = 'array'),
    CONSTRAINT ck_question_localisation_wording_no_html CHECK (wording !~* '<[^>]+>'),
    CONSTRAINT ck_question_localisation_explanation_no_html
        CHECK (explanation IS NULL OR explanation !~* '<[^>]+>'),
    CONSTRAINT ck_question_localisation_tags_no_html CHECK (tags::text !~* '<[^>]+>')
);

COMMENT ON TABLE minduel.question_localisation IS
    'Plain-text wording, optional explanation and tags for one language-specific question version.';
