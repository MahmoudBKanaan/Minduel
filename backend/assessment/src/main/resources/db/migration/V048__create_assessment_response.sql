CREATE TABLE minduel.assessment_response (
    id uuid PRIMARY KEY,
    progress_id uuid NOT NULL,
    item_id uuid NOT NULL,
    answer smallint NOT NULL,
    client_command_id uuid NOT NULL,
    answered_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assessment_response_progress
        FOREIGN KEY (progress_id) REFERENCES minduel.assessment_progress (id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessment_response_item
        FOREIGN KEY (item_id) REFERENCES minduel.assessment_item (id) ON DELETE RESTRICT,
    CONSTRAINT ck_assessment_response_answer CHECK (answer IN (-1, 1)),
    CONSTRAINT uq_assessment_response_progress_item UNIQUE (progress_id, item_id),
    CONSTRAINT uq_assessment_response_progress_command UNIQUE (progress_id, client_command_id),
    CONSTRAINT ck_assessment_response_updated_after_answered CHECK (updated_at >= answered_at)
);

CREATE OR REPLACE FUNCTION minduel.validate_assessment_response_scope()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
          FROM minduel.assessment_progress progress
          JOIN minduel.assessment_item item ON item.id = NEW.item_id
         WHERE progress.id = NEW.progress_id
           AND progress.status = 'IN_PROGRESS'
           AND item.assessment_version_id = progress.assessment_version_id
    ) THEN
        RAISE EXCEPTION 'Assessment response requires active progress and an item from the same version';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER assessment_response_validate_scope
    BEFORE INSERT OR UPDATE ON minduel.assessment_response
    FOR EACH ROW EXECUTE FUNCTION minduel.validate_assessment_response_scope();

COMMENT ON TABLE minduel.assessment_response IS
    'Binary self-report response scoped to one active versioned assessment progress record.';
