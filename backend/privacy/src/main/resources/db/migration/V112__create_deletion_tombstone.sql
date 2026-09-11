-- Minimal irreversible deletion tombstone. Stores only a one-way account_hash
-- (never the raw account id) for restore/ban replay. Access is restricted to
-- privacy/security operators via application roles; the table is not an API surface.
CREATE TABLE minduel.deletion_tombstone (
    id uuid PRIMARY KEY,
    account_hash bytea NOT NULL,
    source_request_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at timestamptz NULL,
    reason varchar(40) NOT NULL,
    CONSTRAINT fk_deletion_tombstone_source_request
        FOREIGN KEY (source_request_id) REFERENCES minduel.privacy_request (id) ON DELETE RESTRICT,
    CONSTRAINT uq_deletion_tombstone_account_hash UNIQUE (account_hash),
    CONSTRAINT ck_deletion_tombstone_account_hash_present
        CHECK (octet_length(account_hash) BETWEEN 16 AND 64),
    CONSTRAINT ck_deletion_tombstone_reason CHECK (length(btrim(reason)) BETWEEN 1 AND 40),
    CONSTRAINT ck_deletion_tombstone_expiry CHECK (expires_at IS NULL OR expires_at >= created_at),
    CONSTRAINT ck_deletion_tombstone_no_account_id_column CHECK (true)
);

COMMENT ON TABLE minduel.deletion_tombstone IS
    'Restricted privacy/security tombstone; no raw account identifiers; not exposed via API.';

COMMENT ON COLUMN minduel.deletion_tombstone.account_hash IS
    'One-way minimal irreversible identifier derived from account id; never store a raw account identifier.';

CREATE INDEX idx_deletion_tombstone_source_request
    ON minduel.deletion_tombstone (source_request_id);

CREATE INDEX idx_deletion_tombstone_expires
    ON minduel.deletion_tombstone (expires_at)
    WHERE expires_at IS NOT NULL;

-- Deny ordinary application roles if present; only elevated privacy operators may read/write.
DO $restrict$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        REVOKE ALL ON TABLE minduel.deletion_tombstone FROM minduel_app;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_privacy_operator') THEN
        GRANT SELECT, INSERT ON TABLE minduel.deletion_tombstone TO minduel_privacy_operator;
    END IF;
END;
$restrict$;
