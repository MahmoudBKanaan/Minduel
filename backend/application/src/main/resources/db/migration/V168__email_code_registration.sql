CREATE TABLE minduel.email_verification_challenge (
    id uuid PRIMARY KEY,
    email_hash bytea NOT NULL,
    purpose varchar(16) NOT NULL CHECK (purpose IN ('REGISTER', 'RESET')),
    code_hash bytea NOT NULL,
    expires_at timestamptz NOT NULL,
    sent_at timestamptz NOT NULL,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
    consumed_at timestamptz,
    UNIQUE (email_hash, purpose)
);

CREATE TABLE minduel.email_password_credential (
    account_id uuid PRIMARY KEY REFERENCES minduel.account(id) ON DELETE CASCADE,
    email_hash bytea NOT NULL UNIQUE,
    email_ciphertext bytea NOT NULL,
    password_hash varchar(255) NOT NULL,
    name_ciphertext bytea NOT NULL,
    sex varchar(16) NOT NULL CHECK (sex IN ('MALE', 'FEMALE', 'OTHER')),
    age_band varchar(16) NOT NULL CHECK (age_band IN ('AGE_18_29', 'AGE_30_39', 'AGE_40_PLUS')),
    created_at timestamptz NOT NULL,
    password_changed_at timestamptz NOT NULL
);

COMMENT ON TABLE minduel.email_password_credential IS
    'Verified email/password identity. Demographic answers are private and never matching weights.';
REVOKE ALL ON minduel.email_password_credential, minduel.email_verification_challenge FROM PUBLIC;
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON minduel.email_password_credential, minduel.email_verification_challenge TO minduel_app;
    END IF;
END $$;
