ALTER TABLE minduel.battle DROP CONSTRAINT ck_battle_state;
ALTER TABLE minduel.battle ADD CONSTRAINT ck_battle_state CHECK (state IN (
    'RESERVED','CONNECTING_CONTROL','CONNECTING_MEDIA','NEGOTIATING_COMPETITION',
    'PREPARING_ROUNDS','ACTIVE','RECOVERING','FINALISING','COMPLETED','TERMINATED'
));
ALTER TABLE minduel.battle DROP CONSTRAINT ck_battle_final_timestamp;
ALTER TABLE minduel.battle ADD CONSTRAINT ck_battle_final_timestamp CHECK (
    state NOT IN ('COMPLETED','TERMINATED') OR completed_at IS NOT NULL
);

CREATE OR REPLACE FUNCTION minduel.protect_final_battle_rule_versions()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF (OLD.state IN ('COMPLETED', 'TERMINATED') OR NEW.state IN ('COMPLETED', 'TERMINATED'))
            AND (NEW.battle_rule_version IS DISTINCT FROM OLD.battle_rule_version
                OR NEW.scoring_rule_version IS DISTINCT FROM OLD.scoring_rule_version
                OR NEW.progression_rule_version IS DISTINCT FROM OLD.progression_rule_version) THEN
        RAISE EXCEPTION 'battle rule versions are immutable at finalisation'
            USING ERRCODE = '23514',
                CONSTRAINT = 'trg_battle_final_rule_versions_immutable';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TABLE minduel.battle_aggregate_snapshot (
    battle_id uuid PRIMARY KEY REFERENCES minduel.battle(id) ON DELETE CASCADE,
    state_json jsonb NOT NULL,
    optimistic_version bigint NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_battle_aggregate_snapshot_object CHECK (jsonb_typeof(state_json) = 'object'),
    CONSTRAINT ck_battle_aggregate_snapshot_version CHECK (optimistic_version >= 0)
);

CREATE TABLE minduel.battle_command_idempotency (
    principal_account_id uuid NOT NULL REFERENCES minduel.account(id),
    client_command_id uuid NOT NULL,
    result_token varchar(255) NOT NULL,
    accepted_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (principal_account_id, client_command_id)
);

CREATE TABLE minduel.battle_deadline (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL REFERENCES minduel.battle(id),
    timeout_kind varchar(40) NOT NULL,
    round_number int NOT NULL,
    fire_at timestamptz NOT NULL,
    idempotency_key varchar(180) NOT NULL UNIQUE,
    cancelled boolean NOT NULL DEFAULT false,
    enqueued_at timestamptz NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_battle_deadline_round CHECK (round_number BETWEEN 0 AND 10),
    CONSTRAINT ck_battle_deadline_kind CHECK (timeout_kind IN (
        'MATCH_ACCEPTANCE','MEDIA_CONNECTION','ANSWER','SCORE','FAIRNESS','DISCUSSION','READINESS','DISCONNECT'
    ))
);
CREATE INDEX idx_battle_deadline_due ON minduel.battle_deadline(fire_at)
    WHERE NOT cancelled AND enqueued_at IS NULL;

CREATE TABLE minduel.battle_timeout_command (
    command_id uuid PRIMARY KEY,
    battle_id uuid NOT NULL REFERENCES minduel.battle(id),
    timeout_kind varchar(40) NOT NULL,
    round_number int NOT NULL,
    idempotency_key varchar(180) NOT NULL UNIQUE,
    due_at timestamptz NOT NULL,
    enqueued_at timestamptz NOT NULL,
    processed_at timestamptz NULL,
    CONSTRAINT ck_battle_timeout_command_round CHECK (round_number BETWEEN 0 AND 10),
    CONSTRAINT ck_battle_timeout_command_kind CHECK (timeout_kind IN (
        'MATCH_ACCEPTANCE','MEDIA_CONNECTION','ANSWER','SCORE','FAIRNESS','DISCUSSION','READINESS','DISCONNECT'
    ))
);
