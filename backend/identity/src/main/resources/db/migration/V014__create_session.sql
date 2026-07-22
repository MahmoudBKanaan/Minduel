CREATE TABLE minduel.session (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    device_id uuid NOT NULL,
    token_family_id uuid NOT NULL,
    refresh_token_hash bytea NOT NULL,
    previous_hash bytea NULL,
    issued_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    rotated_at timestamptz NULL,
    revoked_at timestamptz NULL,
    reuse_detected_at timestamptz NULL,
    CONSTRAINT fk_session_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_session_device
        FOREIGN KEY (device_id) REFERENCES minduel.device (id) ON DELETE RESTRICT,
    CONSTRAINT fk_session_owned_device
        FOREIGN KEY (device_id, account_id) REFERENCES minduel.device (id, account_id) ON DELETE RESTRICT,
    CONSTRAINT uq_session_family_refresh_hash UNIQUE (token_family_id, refresh_token_hash),
    CONSTRAINT ck_session_refresh_hash_not_empty CHECK (octet_length(refresh_token_hash) > 0),
    CONSTRAINT ck_session_previous_hash_not_empty CHECK (previous_hash IS NULL OR octet_length(previous_hash) > 0),
    CONSTRAINT ck_session_expiry_after_issue CHECK (expires_at > issued_at),
    CONSTRAINT ck_session_rotation_after_issue CHECK (rotated_at IS NULL OR rotated_at >= issued_at),
    CONSTRAINT ck_session_revocation_after_issue CHECK (revoked_at IS NULL OR revoked_at >= issued_at),
    CONSTRAINT ck_session_reuse_after_issue CHECK (reuse_detected_at IS NULL OR reuse_detected_at >= issued_at)
);

CREATE INDEX idx_session_account_expires
    ON minduel.session (account_id, expires_at);

CREATE INDEX idx_session_device_id
    ON minduel.session (device_id);
