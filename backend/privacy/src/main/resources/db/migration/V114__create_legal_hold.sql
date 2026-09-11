CREATE TABLE minduel.legal_hold (
    id uuid PRIMARY KEY,
    scope text[] NOT NULL,
    authority_ref varchar(255) NOT NULL,
    starts_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    next_review_at timestamptz NOT NULL,
    status varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_by uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_legal_hold_creator FOREIGN KEY (created_by) REFERENCES minduel.account(id),
    CONSTRAINT ck_legal_hold_scope CHECK (
        cardinality(scope) BETWEEN 1 AND 100
        AND NOT ('*' = ANY(scope))
        AND NOT ('GLOBAL' = ANY(scope))
    ),
    CONSTRAINT ck_legal_hold_authority CHECK (length(btrim(authority_ref)) BETWEEN 1 AND 255),
    CONSTRAINT ck_legal_hold_expiry CHECK (
        expires_at > starts_at AND expires_at <= starts_at + interval '366 days'
    ),
    CONSTRAINT ck_legal_hold_review CHECK (
        next_review_at >= starts_at
        AND next_review_at <= expires_at
        AND next_review_at <= starts_at + interval '90 days'
    ),
    CONSTRAINT ck_legal_hold_status CHECK (status IN ('ACTIVE', 'RELEASED', 'EXPIRED'))
);

CREATE TABLE minduel.legal_hold_audit (
    id uuid PRIMARY KEY,
    legal_hold_id uuid NOT NULL REFERENCES minduel.legal_hold(id) ON DELETE RESTRICT,
    action varchar(30) NOT NULL,
    actor_id uuid NOT NULL REFERENCES minduel.account(id) ON DELETE RESTRICT,
    occurred_at timestamptz NOT NULL,
    reason_ref varchar(255) NOT NULL,
    CONSTRAINT ck_legal_hold_audit_action CHECK (
        action IN ('CREATED', 'REVIEWED', 'SCOPE_CHANGED', 'RELEASED', 'EXPIRED')
    ),
    CONSTRAINT ck_legal_hold_audit_reason CHECK (length(btrim(reason_ref)) BETWEEN 1 AND 255)
);

CREATE INDEX idx_legal_hold_review ON minduel.legal_hold(status, next_review_at);
CREATE INDEX idx_legal_hold_audit_hold_time ON minduel.legal_hold_audit(legal_hold_id, occurred_at);

CREATE OR REPLACE FUNCTION minduel.reject_legal_hold_audit_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'legal_hold_audit is append-only' USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER legal_hold_audit_reject_update
    BEFORE UPDATE OR DELETE ON minduel.legal_hold_audit
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_legal_hold_audit_mutation();
