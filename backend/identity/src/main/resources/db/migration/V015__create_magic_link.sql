CREATE TABLE minduel.magic_link (
    id uuid PRIMARY KEY,
    email_lookup_hash bytea NOT NULL,
    email_ciphertext bytea NOT NULL,
    token_hash bytea NOT NULL,
    requested_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    redeemed_at timestamptz NULL,
    request_ip_hash bytea NOT NULL,
    language char(2) NOT NULL,
    CONSTRAINT uq_magic_link_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_magic_link_email_lookup_hash_not_empty CHECK (octet_length(email_lookup_hash) > 0),
    CONSTRAINT ck_magic_link_email_ciphertext_not_empty CHECK (octet_length(email_ciphertext) > 0),
    CONSTRAINT ck_magic_link_token_hash_not_empty CHECK (octet_length(token_hash) > 0),
    CONSTRAINT ck_magic_link_request_ip_hash_not_empty CHECK (octet_length(request_ip_hash) > 0),
    CONSTRAINT ck_magic_link_expiry_after_request CHECK (expires_at > requested_at),
    CONSTRAINT ck_magic_link_redemption_after_request CHECK (redeemed_at IS NULL OR redeemed_at >= requested_at),
    CONSTRAINT ck_magic_link_language CHECK (language IN ('en', 'ar'))
);

CREATE INDEX idx_magic_link_email_lookup_expires
    ON minduel.magic_link (email_lookup_hash, expires_at);
