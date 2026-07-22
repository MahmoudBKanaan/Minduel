CREATE TABLE minduel.item_weight (
    assessment_item_id uuid NOT NULL,
    dimension_id smallint NOT NULL,
    weight numeric(8,6) NOT NULL,
    CONSTRAINT pk_item_weight PRIMARY KEY (assessment_item_id, dimension_id),
    CONSTRAINT fk_item_weight_item
        FOREIGN KEY (assessment_item_id) REFERENCES minduel.assessment_item (id) ON DELETE RESTRICT,
    CONSTRAINT fk_item_weight_dimension
        FOREIGN KEY (dimension_id) REFERENCES minduel.affinity_dimension (id) ON DELETE RESTRICT,
    CONSTRAINT ck_item_weight_range CHECK (weight BETWEEN -1 AND 1)
);

CREATE OR REPLACE FUNCTION minduel.validate_assessment_item_weight_count()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.lifecycle = 'ACTIVE' AND OLD.lifecycle <> 'ACTIVE' AND EXISTS (
        SELECT 1
          FROM minduel.assessment_item item
          LEFT JOIN minduel.item_weight item_weight
            ON item_weight.assessment_item_id = item.id
         WHERE item.assessment_version_id = NEW.id
         GROUP BY item.id
        HAVING count(item_weight.dimension_id) <> 32
    ) THEN
        RAISE EXCEPTION 'Every assessment item requires exactly 32 weights before publication';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER assessment_version_validate_item_weights
    BEFORE UPDATE OF lifecycle ON minduel.assessment_version
    FOR EACH ROW EXECUTE FUNCTION minduel.validate_assessment_item_weight_count();

CREATE OR REPLACE FUNCTION minduel.protect_published_item_weights()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    target_item_id uuid := CASE WHEN TG_OP = 'DELETE' THEN OLD.assessment_item_id
                               ELSE NEW.assessment_item_id END;
BEGIN
    IF EXISTS (
        SELECT 1
          FROM minduel.assessment_item item
          JOIN minduel.assessment_version version ON version.id = item.assessment_version_id
         WHERE item.id = target_item_id
           AND version.lifecycle = 'ACTIVE'
    ) THEN
        RAISE EXCEPTION 'Published assessment item weights are immutable';
    END IF;
    RETURN CASE WHEN TG_OP = 'DELETE' THEN OLD ELSE NEW END;
END;
$$;

CREATE TRIGGER item_weight_protect_published
    BEFORE INSERT OR UPDATE OR DELETE ON minduel.item_weight
    FOR EACH ROW EXECUTE FUNCTION minduel.protect_published_item_weights();

COMMENT ON TABLE minduel.item_weight IS
    'Signed item contribution to each of exactly 32 Affinity Vector dimensions at publication.';
