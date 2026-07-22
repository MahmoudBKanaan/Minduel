CREATE TABLE minduel.adult_eligibility (
    account_id uuid PRIMARY KEY,
    eligible boolean NOT NULL,
    method varchar(30) NOT NULL,
    verified_at timestamptz NOT NULL,
    expires_at timestamptz NULL,
    evidence_reference varchar(255) NULL,
    CONSTRAINT fk_adult_eligibility_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_adult_eligibility_method_not_blank CHECK (length(btrim(method)) > 0),
    CONSTRAINT ck_adult_eligibility_expiry_after_verification CHECK (
        expires_at IS NULL OR expires_at > verified_at
    ),
    CONSTRAINT ck_adult_eligibility_evidence_reference_not_blank CHECK (
        evidence_reference IS NULL OR length(btrim(evidence_reference)) > 0
    )
);

CREATE INDEX idx_adult_eligibility_expires
    ON minduel.adult_eligibility (expires_at)
    WHERE expires_at IS NOT NULL;

COMMENT ON TABLE minduel.adult_eligibility IS
    'Stores an adult-eligibility outcome and opaque evidence reference only; birth dates are prohibited unless separately approved.';
