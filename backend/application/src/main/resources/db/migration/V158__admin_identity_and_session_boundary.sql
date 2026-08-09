-- The two identity tables were temporarily created by the deterministic local
-- seed before this migration existed. IF NOT EXISTS upgrades those supported
-- local databases while fresh databases still receive the canonical schema.
CREATE TABLE IF NOT EXISTS minduel.local_admin_identity (
    id uuid PRIMARY KEY,
    issuer varchar(255) NOT NULL,
    subject varchar(255) NOT NULL,
    display_name varchar(120) NOT NULL,
    active boolean NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT uq_local_admin_identity_issuer_subject UNIQUE (issuer, subject)
);

CREATE TABLE IF NOT EXISTS minduel.local_admin_role (
    admin_identity_id uuid NOT NULL
        REFERENCES minduel.local_admin_identity(id) ON DELETE RESTRICT,
    role varchar(40) NOT NULL CHECK (role IN (
        'CONTENT_EDITOR', 'CONTENT_REVIEWER', 'MODERATOR', 'TRUST_SAFETY_LEAD',
        'PRIVACY_OPERATOR', 'SUPPORT_AGENT', 'SYSTEM_ADMINISTRATOR', 'SECURITY_AUDITOR'
    )),
    PRIMARY KEY (admin_identity_id, role)
);

CREATE TABLE minduel.admin_session (
    id uuid PRIMARY KEY,
    admin_identity_id uuid NOT NULL
        REFERENCES minduel.local_admin_identity(id) ON DELETE RESTRICT,
    token_hash varchar(64) NOT NULL,
    created_at timestamptz NOT NULL,
    last_seen_at timestamptz NOT NULL,
    inactivity_expires_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    step_up_expires_at timestamptz,
    revoked_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT uq_admin_session_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_admin_session_expiry CHECK (
        last_seen_at >= created_at
        AND inactivity_expires_at > last_seen_at
        AND expires_at > created_at
        AND inactivity_expires_at <= expires_at
        AND (step_up_expires_at IS NULL OR step_up_expires_at > created_at)
        AND (revoked_at IS NULL OR revoked_at >= created_at)
    )
);

CREATE INDEX ix_admin_session_identity_active
    ON minduel.admin_session (admin_identity_id, expires_at)
    WHERE revoked_at IS NULL;

REVOKE ALL ON minduel.local_admin_identity, minduel.local_admin_role, minduel.admin_session FROM PUBLIC;
