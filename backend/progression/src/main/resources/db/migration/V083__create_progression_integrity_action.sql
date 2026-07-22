CREATE TABLE minduel.progression_integrity_action (
    id uuid PRIMARY KEY,
    experience_award_id uuid NOT NULL,
    action varchar(30) NOT NULL,
    reason_code varchar(60) NOT NULL,
    requested_by uuid NOT NULL,
    approved_by uuid NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_progression_integrity_action_award
        FOREIGN KEY (experience_award_id) REFERENCES minduel.experience_award(id),
    CONSTRAINT fk_progression_integrity_action_requester
        FOREIGN KEY (requested_by) REFERENCES minduel.account(id),
    CONSTRAINT fk_progression_integrity_action_approver
        FOREIGN KEY (approved_by) REFERENCES minduel.account(id),
    CONSTRAINT ck_progression_integrity_action_value CHECK (
        action IN ('HOLD', 'RELEASE', 'CORRECTION', 'REVERSAL')
    ),
    CONSTRAINT ck_progression_integrity_action_reason CHECK (
        length(btrim(reason_code)) BETWEEN 1 AND 60
    ),
    CONSTRAINT ck_progression_integrity_action_dual_approval CHECK (
        action <> 'CORRECTION'
        OR (approved_by IS NOT NULL AND requested_by <> approved_by)
    ),
    CONSTRAINT ck_progression_integrity_action_separation CHECK (
        approved_by IS NULL OR requested_by <> approved_by
    )
);

CREATE INDEX idx_progression_integrity_action_award_created
    ON minduel.progression_integrity_action (experience_award_id, created_at DESC);

CREATE INDEX idx_progression_integrity_action_requester_created
    ON minduel.progression_integrity_action (requested_by, created_at DESC);

CREATE OR REPLACE FUNCTION minduel.reject_progression_integrity_action_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'progression_integrity_action is immutable' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_progression_integrity_action_immutable
BEFORE UPDATE OR DELETE ON minduel.progression_integrity_action
FOR EACH ROW EXECUTE FUNCTION minduel.reject_progression_integrity_action_mutation();
