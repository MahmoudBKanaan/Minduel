CREATE TABLE minduel.moderation_action (
    id uuid PRIMARY KEY,
    case_id uuid NOT NULL,
    target_account_id uuid NOT NULL,
    action_type varchar(30) NOT NULL,
    reason_code varchar(60) NOT NULL,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NULL,
    actor_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_moderation_action_case FOREIGN KEY (case_id) REFERENCES minduel.moderation_case(id),
    CONSTRAINT fk_moderation_action_target FOREIGN KEY (target_account_id) REFERENCES minduel.account(id),
    CONSTRAINT fk_moderation_action_actor FOREIGN KEY (actor_id) REFERENCES minduel.account(id),
    CONSTRAINT ck_moderation_action_type CHECK (
        action_type IN ('INFORMATION', 'WARNING', 'RESTRICTION', 'SUSPENSION', 'PERMANENT_BAN')
    ),
    CONSTRAINT ck_moderation_action_reason CHECK (length(btrim(reason_code)) BETWEEN 1 AND 60),
    CONSTRAINT ck_moderation_action_time CHECK (ends_at IS NULL OR ends_at >= starts_at)
);

CREATE INDEX idx_moderation_action_case_created
    ON minduel.moderation_action (case_id, created_at DESC);

CREATE INDEX idx_moderation_action_target_starts
    ON minduel.moderation_action (target_account_id, starts_at DESC);

CREATE INDEX idx_moderation_action_type_starts
    ON minduel.moderation_action (action_type, starts_at DESC);

CREATE OR REPLACE FUNCTION minduel.reject_moderation_action_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'moderation_action is immutable' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_moderation_action_immutable
BEFORE UPDATE OR DELETE ON minduel.moderation_action
FOR EACH ROW EXECUTE FUNCTION minduel.reject_moderation_action_mutation();
