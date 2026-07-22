CREATE TABLE minduel.competition_vector (
    competition_version_id uuid PRIMARY KEY,
    values vector(32) NOT NULL,
    algorithm_version varchar(40) NOT NULL,
    CONSTRAINT fk_competition_vector_version
        FOREIGN KEY (competition_version_id) REFERENCES minduel.competition_version (id) ON DELETE RESTRICT,
    CONSTRAINT ck_competition_vector_dimensions CHECK (vector_dims(values) = 32),
    CONSTRAINT ck_competition_vector_algorithm_version_not_blank
        CHECK (char_length(btrim(algorithm_version)) BETWEEN 1 AND 40)
);

CREATE OR REPLACE FUNCTION minduel.protect_active_competition_vector()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    governed_lifecycle varchar(20);
BEGIN
    IF TG_OP <> 'INSERT' THEN
        SELECT lifecycle INTO governed_lifecycle
          FROM minduel.competition_version
         WHERE id = OLD.competition_version_id;
        IF governed_lifecycle = 'ACTIVE' THEN
            RAISE EXCEPTION 'competition vector is immutable after activation'
                USING ERRCODE = '23514',
                    CONSTRAINT = 'trg_competition_vector_immutable_after_activation';
        END IF;
    END IF;
    IF TG_OP <> 'DELETE' THEN
        SELECT lifecycle INTO governed_lifecycle
          FROM minduel.competition_version
         WHERE id = NEW.competition_version_id;
        IF governed_lifecycle = 'ACTIVE' THEN
            RAISE EXCEPTION 'competition vector is immutable after activation'
                USING ERRCODE = '23514',
                    CONSTRAINT = 'trg_competition_vector_immutable_after_activation';
        END IF;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_competition_vector_immutable_after_activation
BEFORE INSERT OR UPDATE OR DELETE ON minduel.competition_vector
FOR EACH ROW EXECUTE FUNCTION minduel.protect_active_competition_vector();

COMMENT ON TABLE minduel.competition_vector IS
    'Versioned 32-dimensional competition representation, immutable after activation.';
