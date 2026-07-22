CREATE TABLE minduel.experience_award (
    id uuid PRIMARY KEY,
    battle_id uuid NOT NULL,
    account_id uuid NOT NULL,
    amount numeric(5,2) NOT NULL,
    previous_total numeric(7,2) NOT NULL,
    new_total numeric(7,2) NOT NULL,
    status varchar(20) NOT NULL,
    rule_version varchar(40) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    applied_at timestamptz NULL,
    CONSTRAINT fk_experience_award_battle FOREIGN KEY (battle_id) REFERENCES minduel.battle(id),
    CONSTRAINT fk_experience_award_account FOREIGN KEY (account_id) REFERENCES minduel.account(id),
    CONSTRAINT uq_experience_award_battle_account UNIQUE (battle_id, account_id),
    CONSTRAINT ck_experience_award_amount CHECK (amount BETWEEN 0 AND 1),
    CONSTRAINT ck_experience_award_totals CHECK (
        previous_total BETWEEN 0 AND 1000 AND new_total BETWEEN 0 AND 1000
    ),
    CONSTRAINT ck_experience_award_total_change CHECK (new_total = previous_total + amount),
    CONSTRAINT ck_experience_award_status CHECK (status IN ('PENDING', 'APPLIED', 'HELD', 'REVERSED')),
    CONSTRAINT ck_experience_award_rule_version CHECK (length(btrim(rule_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_experience_award_applied_time CHECK (
        applied_at IS NULL OR applied_at >= created_at
    )
);

CREATE INDEX idx_experience_award_account_created
    ON minduel.experience_award (account_id, created_at DESC);

CREATE INDEX idx_experience_award_status_created
    ON minduel.experience_award (status, created_at);
