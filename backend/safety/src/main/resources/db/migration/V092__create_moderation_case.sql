CREATE TABLE minduel.moderation_case (
    id uuid PRIMARY KEY,
    primary_report_id uuid NOT NULL,
    assigned_to uuid NULL,
    state varchar(30) NOT NULL,
    priority varchar(20) NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    opened_at timestamptz NOT NULL,
    due_at timestamptz NOT NULL,
    closed_at timestamptz NULL,
    CONSTRAINT fk_moderation_case_primary_report FOREIGN KEY (primary_report_id) REFERENCES minduel.report(id),
    CONSTRAINT fk_moderation_case_assignee FOREIGN KEY (assigned_to) REFERENCES minduel.account(id),
    CONSTRAINT uq_moderation_case_primary_report UNIQUE (primary_report_id),
    CONSTRAINT ck_moderation_case_state CHECK (
        state IN ('OPEN', 'TRIAGED', 'IN_REVIEW', 'ACTIONED', 'APPEALED', 'CLOSED')
    ),
    CONSTRAINT ck_moderation_case_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT ck_moderation_case_version CHECK (version >= 0),
    CONSTRAINT ck_moderation_case_due_time CHECK (due_at >= opened_at),
    CONSTRAINT ck_moderation_case_closed_state CHECK (
        (state = 'CLOSED') = (closed_at IS NOT NULL)
        AND (closed_at IS NULL OR closed_at >= opened_at)
    )
);

CREATE INDEX idx_moderation_case_state_priority_due
    ON minduel.moderation_case (state, priority, due_at);

CREATE INDEX idx_moderation_case_assignee_state
    ON minduel.moderation_case (assigned_to, state)
    WHERE assigned_to IS NOT NULL;

CREATE OR REPLACE FUNCTION minduel.enforce_moderation_case_workflow()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.state = OLD.state THEN
        RETURN NEW;
    END IF;
    IF NOT (
        (OLD.state = 'OPEN' AND NEW.state IN ('TRIAGED', 'CLOSED'))
        OR (OLD.state = 'TRIAGED' AND NEW.state IN ('IN_REVIEW', 'CLOSED'))
        OR (OLD.state = 'IN_REVIEW' AND NEW.state IN ('ACTIONED', 'CLOSED'))
        OR (OLD.state = 'ACTIONED' AND NEW.state IN ('APPEALED', 'CLOSED'))
        OR (OLD.state = 'APPEALED' AND NEW.state IN ('IN_REVIEW', 'CLOSED'))
    ) THEN
        RAISE EXCEPTION 'invalid moderation case state transition: % to %', OLD.state, NEW.state
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_moderation_case_workflow
BEFORE UPDATE OF state ON minduel.moderation_case
FOR EACH ROW EXECUTE FUNCTION minduel.enforce_moderation_case_workflow();
