CREATE TABLE minduel.battle_result (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    outcome varchar(40) NOT NULL,
    finalised_at timestamptz NOT NULL,
    rule_version varchar(40) NOT NULL,
    account_a_raw smallint NOT NULL,
    account_b_raw smallint NOT NULL,
    account_a_strikes smallint NOT NULL,
    account_b_strikes smallint NOT NULL,
    account_a_penalty smallint NOT NULL,
    account_b_penalty smallint NOT NULL,
    account_a_adjusted smallint NOT NULL,
    account_b_adjusted smallint NOT NULL,
    winner_account_id uuid NULL,
    CONSTRAINT uq_battle_result_battle UNIQUE (battle_id),
    CONSTRAINT fk_battle_result_battle FOREIGN KEY (battle_id) REFERENCES minduel.battle(id),
    CONSTRAINT fk_battle_result_winner FOREIGN KEY (winner_account_id) REFERENCES minduel.account(id),
    CONSTRAINT ck_battle_result_outcome CHECK (
        outcome IN ('ACCOUNT_A_WIN', 'ACCOUNT_B_WIN', 'DRAW', 'NO_CONTEST')
    ),
    CONSTRAINT ck_battle_result_rule_version CHECK (length(btrim(rule_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_battle_result_raw_scores CHECK (
        account_a_raw BETWEEN 0 AND 100 AND account_b_raw BETWEEN 0 AND 100
    ),
    CONSTRAINT ck_battle_result_strikes CHECK (
        account_a_strikes BETWEEN 0 AND 10 AND account_b_strikes BETWEEN 0 AND 10
    ),
    CONSTRAINT ck_battle_result_penalties CHECK (
        account_a_penalty IN (0, 10) AND account_b_penalty IN (0, 10)
    ),
    CONSTRAINT ck_battle_result_adjusted_scores CHECK (
        account_a_adjusted BETWEEN 0 AND 100 AND account_b_adjusted BETWEEN 0 AND 100
    ),
    CONSTRAINT ck_battle_result_adjustment CHECK (
        account_a_adjusted = GREATEST(0, account_a_raw - account_a_penalty)
        AND account_b_adjusted = GREATEST(0, account_b_raw - account_b_penalty)
    ),
    CONSTRAINT ck_battle_result_winner CHECK (
        (outcome IN ('DRAW', 'NO_CONTEST') AND winner_account_id IS NULL)
        OR (outcome IN ('ACCOUNT_A_WIN', 'ACCOUNT_B_WIN') AND winner_account_id IS NOT NULL)
    )
);

CREATE INDEX idx_battle_result_winner_finalised
    ON minduel.battle_result (winner_account_id, finalised_at DESC)
    WHERE winner_account_id IS NOT NULL;

CREATE INDEX idx_battle_result_finalised
    ON minduel.battle_result (finalised_at DESC);

CREATE OR REPLACE FUNCTION minduel.reject_battle_result_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'battle_result is immutable' USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_battle_result_immutable
BEFORE UPDATE OR DELETE ON minduel.battle_result
FOR EACH ROW EXECUTE FUNCTION minduel.reject_battle_result_mutation();
