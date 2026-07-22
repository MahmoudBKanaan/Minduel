CREATE TABLE minduel.consistency_pair (
    id uuid PRIMARY KEY,
    assessment_version_id uuid NOT NULL,
    first_item_id uuid NOT NULL,
    second_item_id uuid NOT NULL,
    relation varchar(20) NOT NULL,
    weight numeric(6,5) NOT NULL,
    CONSTRAINT fk_consistency_pair_version
        FOREIGN KEY (assessment_version_id) REFERENCES minduel.assessment_version (id) ON DELETE RESTRICT,
    CONSTRAINT fk_consistency_pair_first_item
        FOREIGN KEY (first_item_id) REFERENCES minduel.assessment_item (id) ON DELETE RESTRICT,
    CONSTRAINT fk_consistency_pair_second_item
        FOREIGN KEY (second_item_id) REFERENCES minduel.assessment_item (id) ON DELETE RESTRICT,
    CONSTRAINT uq_consistency_pair_version_items
        UNIQUE (assessment_version_id, first_item_id, second_item_id),
    CONSTRAINT ck_consistency_pair_items_differ CHECK (first_item_id <> second_item_id),
    CONSTRAINT ck_consistency_pair_relation CHECK (relation IN ('SAME', 'OPPOSED')),
    CONSTRAINT ck_consistency_pair_weight_range CHECK (weight BETWEEN 0 AND 1)
);

CREATE INDEX idx_consistency_pair_assessment_version
    ON minduel.consistency_pair (assessment_version_id, id);

CREATE INDEX idx_consistency_pair_first_item
    ON minduel.consistency_pair (first_item_id);

CREATE INDEX idx_consistency_pair_second_item
    ON minduel.consistency_pair (second_item_id);

CREATE OR REPLACE FUNCTION minduel.validate_consistency_pair_version()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
          FROM minduel.assessment_item first_item
          JOIN minduel.assessment_item second_item
            ON second_item.id = NEW.second_item_id
         WHERE first_item.id = NEW.first_item_id
           AND first_item.assessment_version_id = NEW.assessment_version_id
           AND second_item.assessment_version_id = NEW.assessment_version_id
    ) THEN
        RAISE EXCEPTION 'Consistency-pair items must belong to the declared assessment version';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER consistency_pair_validate_version
    BEFORE INSERT OR UPDATE ON minduel.consistency_pair
    FOR EACH ROW EXECUTE FUNCTION minduel.validate_consistency_pair_version();

COMMENT ON TABLE minduel.consistency_pair IS
    'Version-owned SAME or OPPOSED item relationship used only for assessment quality checks.';
