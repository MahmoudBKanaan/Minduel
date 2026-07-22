CREATE TABLE minduel.account (
    id uuid PRIMARY KEY,
    status varchar(32) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deletion_requested_at timestamptz NULL,
    deleted_at timestamptz NULL,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT ck_account_status CHECK (
        status IN (
            'ACTIVE',
            'RESTRICTED',
            'SUSPENDED',
            'BANNED',
            'DELETION_PENDING',
            'DELETED'
        )
    ),
    CONSTRAINT ck_account_version_nonnegative CHECK (version >= 0)
);

CREATE INDEX idx_account_status ON minduel.account (status);

CREATE TRIGGER account_set_updated_at
    BEFORE UPDATE ON minduel.account
    FOR EACH ROW
    EXECUTE FUNCTION minduel.set_updated_at();
