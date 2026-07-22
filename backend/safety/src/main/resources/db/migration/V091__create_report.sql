CREATE TABLE minduel.report (
    id uuid PRIMARY KEY,
    reporter_account_id uuid NOT NULL,
    target_account_id uuid NOT NULL,
    battle_id uuid NULL,
    reason_code varchar(60) NOT NULL,
    note_ciphertext bytea NULL,
    severity varchar(20) NOT NULL,
    status varchar(20) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_report_reporter FOREIGN KEY (reporter_account_id) REFERENCES minduel.account(id),
    CONSTRAINT fk_report_target FOREIGN KEY (target_account_id) REFERENCES minduel.account(id),
    CONSTRAINT fk_report_battle FOREIGN KEY (battle_id) REFERENCES minduel.battle(id),
    CONSTRAINT ck_report_distinct_accounts CHECK (reporter_account_id <> target_account_id),
    CONSTRAINT ck_report_reason CHECK (length(btrim(reason_code)) BETWEEN 1 AND 60),
    CONSTRAINT ck_report_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT ck_report_status CHECK (
        status IN ('SUBMITTED', 'TRIAGED', 'INVESTIGATING', 'RESOLVED', 'DISMISSED')
    )
);

CREATE INDEX idx_report_status_severity_created
    ON minduel.report (status, severity, created_at);

CREATE INDEX idx_report_target_created
    ON minduel.report (target_account_id, created_at DESC);

CREATE INDEX idx_report_battle
    ON minduel.report (battle_id)
    WHERE battle_id IS NOT NULL;
