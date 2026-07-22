CREATE TABLE minduel.alias_history (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    alias_ciphertext bytea NOT NULL,
    alias_lookup_hash bytea NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reason varchar(40) NOT NULL,
    CONSTRAINT fk_alias_history_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_alias_history_ciphertext_not_empty CHECK (octet_length(alias_ciphertext) > 0),
    CONSTRAINT ck_alias_history_lookup_hash_not_empty CHECK (octet_length(alias_lookup_hash) > 0),
    CONSTRAINT ck_alias_history_reason_not_blank CHECK (length(btrim(reason)) > 0)
);

CREATE INDEX idx_alias_history_account_changed
    ON minduel.alias_history (account_id, changed_at DESC);

COMMENT ON TABLE minduel.alias_history IS
    'Restricted-retention encrypted alias history; access is limited to approved domain workflows.';
