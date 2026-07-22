CREATE TABLE minduel.identity_provider (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    issuer varchar(255) NOT NULL,
    subject varchar(255) NOT NULL,
    email_ciphertext bytea NULL,
    email_verified boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_identity_provider_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT uq_identity_provider_issuer_subject UNIQUE (issuer, subject),
    CONSTRAINT ck_identity_provider_issuer_not_blank CHECK (length(btrim(issuer)) > 0),
    CONSTRAINT ck_identity_provider_subject_not_blank CHECK (length(btrim(subject)) > 0)
);

CREATE INDEX idx_identity_provider_account_id
    ON minduel.identity_provider (account_id);

COMMENT ON COLUMN minduel.identity_provider.email_ciphertext IS
    'Optional provider email encrypted before persistence; plaintext email is prohibited.';
