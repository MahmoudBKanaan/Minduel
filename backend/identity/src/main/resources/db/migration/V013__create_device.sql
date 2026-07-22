CREATE TABLE minduel.device (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    display_name varchar(100) NOT NULL,
    platform varchar(20) NOT NULL,
    app_version varchar(40) NOT NULL,
    risk_state varchar(32) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at timestamptz NULL,
    CONSTRAINT fk_device_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_device_id_account UNIQUE (id, account_id),
    CONSTRAINT ck_device_display_name_not_blank CHECK (length(btrim(display_name)) > 0),
    CONSTRAINT ck_device_platform_not_blank CHECK (length(btrim(platform)) > 0),
    CONSTRAINT ck_device_app_version_not_blank CHECK (length(btrim(app_version)) > 0),
    CONSTRAINT ck_device_risk_state_not_blank CHECK (length(btrim(risk_state)) > 0),
    CONSTRAINT ck_device_last_seen_not_before_creation CHECK (last_seen_at >= created_at),
    CONSTRAINT ck_device_revoked_not_before_creation CHECK (revoked_at IS NULL OR revoked_at >= created_at)
);

CREATE INDEX idx_device_account_last_seen
    ON minduel.device (account_id, last_seen_at DESC);
