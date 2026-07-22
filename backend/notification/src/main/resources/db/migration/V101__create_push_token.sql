-- Push delivery credentials. token_ciphertext and token_lookup_hash must never be logged
-- or returned in cleartext API/error payloads.
CREATE TABLE minduel.push_token (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    device_id uuid NOT NULL,
    provider varchar(20) NOT NULL,
    token_ciphertext bytea NOT NULL,
    token_lookup_hash bytea NOT NULL,
    app_version varchar(40) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_used_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    invalidated_at timestamptz NULL,
    CONSTRAINT fk_push_token_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT fk_push_token_device
        FOREIGN KEY (device_id) REFERENCES minduel.device (id) ON DELETE RESTRICT,
    CONSTRAINT fk_push_token_owned_device
        FOREIGN KEY (device_id, account_id) REFERENCES minduel.device (id, account_id) ON DELETE RESTRICT,
    CONSTRAINT uq_push_token_provider_lookup
        UNIQUE (provider, token_lookup_hash),
    CONSTRAINT ck_push_token_provider CHECK (provider IN ('FCM')),
    CONSTRAINT ck_push_token_ciphertext_present CHECK (octet_length(token_ciphertext) > 0),
    CONSTRAINT ck_push_token_lookup_hash_present CHECK (octet_length(token_lookup_hash) > 0),
    CONSTRAINT ck_push_token_app_version CHECK (length(btrim(app_version)) BETWEEN 1 AND 40),
    CONSTRAINT ck_push_token_last_used CHECK (last_used_at >= created_at),
    CONSTRAINT ck_push_token_invalidated CHECK (invalidated_at IS NULL OR invalidated_at >= created_at)
);

CREATE INDEX idx_push_token_account_active
    ON minduel.push_token (account_id, last_used_at DESC)
    WHERE invalidated_at IS NULL;

CREATE INDEX idx_push_token_device
    ON minduel.push_token (device_id);
