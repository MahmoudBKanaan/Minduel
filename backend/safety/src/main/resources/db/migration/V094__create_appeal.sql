CREATE TABLE minduel.appeal (
    id uuid PRIMARY KEY,
    moderation_action_id uuid NOT NULL,
    appellant_account_id uuid NOT NULL,
    statement_ciphertext bytea NOT NULL,
    state varchar(30) NOT NULL,
    reviewer_id uuid NULL,
    submitted_at timestamptz NOT NULL,
    decided_at timestamptz NULL,
    decision varchar(30) NULL,
    CONSTRAINT fk_appeal_moderation_action
        FOREIGN KEY (moderation_action_id) REFERENCES minduel.moderation_action(id),
    CONSTRAINT fk_appeal_appellant FOREIGN KEY (appellant_account_id) REFERENCES minduel.account(id),
    CONSTRAINT fk_appeal_reviewer FOREIGN KEY (reviewer_id) REFERENCES minduel.account(id),
    CONSTRAINT ck_appeal_statement_present CHECK (octet_length(statement_ciphertext) > 0),
    CONSTRAINT ck_appeal_state CHECK (
        state IN (
            'SUBMITTED', 'ELIGIBILITY_REVIEW', 'IN_REVIEW',
            'UPHELD', 'MODIFIED', 'OVERTURNED'
        )
    ),
    CONSTRAINT ck_appeal_decision CHECK (
        decision IS NULL OR decision IN ('UPHOLD', 'MODIFY', 'OVERTURN')
    ),
    CONSTRAINT ck_appeal_decided_state CHECK (
        (state IN ('UPHELD', 'MODIFIED', 'OVERTURNED'))
            = (reviewer_id IS NOT NULL AND decided_at IS NOT NULL AND decision IS NOT NULL)
        AND (decided_at IS NULL OR decided_at >= submitted_at)
    )
);

CREATE INDEX idx_appeal_action_submitted
    ON minduel.appeal (moderation_action_id, submitted_at DESC);

CREATE INDEX idx_appeal_appellant_submitted
    ON minduel.appeal (appellant_account_id, submitted_at DESC);

CREATE INDEX idx_appeal_state_submitted
    ON minduel.appeal (state, submitted_at);

CREATE OR REPLACE FUNCTION minduel.enforce_appeal_reviewer_separation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    original_actor uuid;
    original_action varchar(30);
BEGIN
    IF NEW.reviewer_id IS NULL THEN
        RETURN NEW;
    END IF;
    SELECT actor_id, action_type
      INTO original_actor, original_action
      FROM minduel.moderation_action
     WHERE id = NEW.moderation_action_id;
    IF original_action IN ('RESTRICTION', 'SUSPENSION', 'PERMANENT_BAN')
       AND NEW.reviewer_id = original_actor THEN
        RAISE EXCEPTION 'significant sanction appeal reviewer must differ from original actor'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_appeal_reviewer_separation
BEFORE INSERT OR UPDATE ON minduel.appeal
FOR EACH ROW EXECUTE FUNCTION minduel.enforce_appeal_reviewer_separation();
