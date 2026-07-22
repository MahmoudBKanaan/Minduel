CREATE TABLE minduel.assessment_item_localisation (
    id uuid PRIMARY KEY,
    assessment_item_id uuid NOT NULL,
    language char(2) NOT NULL,
    wording text NOT NULL,
    option_a text NOT NULL,
    option_b text NOT NULL,
    wording_hash char(64) NOT NULL,
    reviewed_by uuid NULL,
    CONSTRAINT fk_assessment_item_localisation_item
        FOREIGN KEY (assessment_item_id) REFERENCES minduel.assessment_item (id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessment_item_localisation_reviewer
        FOREIGN KEY (reviewed_by) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_item_localisation_item_language
        UNIQUE (assessment_item_id, language),
    CONSTRAINT ck_assessment_item_localisation_language CHECK (language IN ('en', 'ar')),
    CONSTRAINT ck_assessment_item_localisation_wording_not_blank CHECK (length(btrim(wording)) > 0),
    CONSTRAINT ck_assessment_item_localisation_option_a_not_blank CHECK (length(btrim(option_a)) > 0),
    CONSTRAINT ck_assessment_item_localisation_option_b_not_blank CHECK (length(btrim(option_b)) > 0),
    CONSTRAINT ck_assessment_item_localisation_wording_hash_sha256
        CHECK (wording_hash ~ '^[0-9a-f]{64}$')
);

COMMENT ON TABLE minduel.assessment_item_localisation IS
    'Human-reviewed English or Arabic assessment wording; one localisation per item and language.';
