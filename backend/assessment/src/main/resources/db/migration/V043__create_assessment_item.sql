CREATE TABLE minduel.assessment_item (
    id uuid PRIMARY KEY,
    assessment_version_id uuid NOT NULL,
    stable_key varchar(80) NOT NULL,
    ordinal int NOT NULL,
    reverse_key boolean NOT NULL,
    item_quality numeric(6,5) NOT NULL,
    lifecycle varchar(20) NOT NULL,
    CONSTRAINT fk_assessment_item_version
        FOREIGN KEY (assessment_version_id) REFERENCES minduel.assessment_version (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_item_version_stable_key
        UNIQUE (assessment_version_id, stable_key),
    CONSTRAINT uq_assessment_item_version_ordinal
        UNIQUE (assessment_version_id, ordinal),
    CONSTRAINT ck_assessment_item_stable_key_not_blank CHECK (length(btrim(stable_key)) > 0),
    CONSTRAINT ck_assessment_item_ordinal_range CHECK (ordinal BETWEEN 1 AND 100),
    CONSTRAINT ck_assessment_item_quality_range CHECK (item_quality BETWEEN 0 AND 1),
    CONSTRAINT ck_assessment_item_lifecycle
        CHECK (lifecycle IN ('DRAFT', 'ACTIVE', 'RETIRED'))
);

COMMENT ON TABLE minduel.assessment_item IS
    'Immutable version-owned binary assessment item metadata; wording and weights are separately versioned.';
