-- Privacy export and deletion requests. Status transitions are audited; one active
-- deletion per account is enforced; request-rate lookups use account/type/time indexes.
CREATE TABLE minduel.privacy_request (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL,
    type varchar(20) NOT NULL,
    status varchar(30) NOT NULL,
    requested_at timestamptz NOT NULL,
    due_at timestamptz NOT NULL,
    completed_at timestamptz NULL,
    export_object_key varchar(255) NULL,
    expires_at timestamptz NULL,
    retained_scope jsonb NOT NULL DEFAULT '[]'::jsonb,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT fk_privacy_request_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT,
    CONSTRAINT ck_privacy_request_type CHECK (type IN ('EXPORT', 'DELETION')),
    CONSTRAINT ck_privacy_request_status CHECK (
        status IN (
            'REQUESTED',
            'RESTRICTED',
            'PROCESSING',
            'READY',
            'COMPLETED',
            'FAILED',
            'EXPIRED',
            'RECOVERED'
        )
    ),
    CONSTRAINT ck_privacy_request_due CHECK (due_at >= requested_at),
    CONSTRAINT ck_privacy_request_completed CHECK (
        completed_at IS NULL OR completed_at >= requested_at
    ),
    CONSTRAINT ck_privacy_request_expires CHECK (
        expires_at IS NULL OR expires_at >= requested_at
    ),
    CONSTRAINT ck_privacy_request_export_key CHECK (
        export_object_key IS NULL OR length(btrim(export_object_key)) BETWEEN 1 AND 255
    ),
    CONSTRAINT ck_privacy_request_retained_scope CHECK (jsonb_typeof(retained_scope) = 'array'),
    CONSTRAINT ck_privacy_request_version CHECK (version >= 0),
    CONSTRAINT ck_privacy_request_type_status CHECK (
        (type = 'DELETION' AND status IN (
            'REQUESTED', 'RESTRICTED', 'PROCESSING', 'COMPLETED', 'FAILED', 'RECOVERED'
        ))
        OR (type = 'EXPORT' AND status IN (
            'REQUESTED', 'PROCESSING', 'READY', 'EXPIRED', 'FAILED', 'COMPLETED'
        ))
    ),
    CONSTRAINT ck_privacy_request_terminal_times CHECK (
        (status IN ('COMPLETED', 'READY', 'FAILED', 'EXPIRED', 'RECOVERED'))
            = (completed_at IS NOT NULL)
    )
);

-- At most one in-flight deletion per account (rate/workflow integrity).
CREATE UNIQUE INDEX uq_privacy_request_one_active_deletion
    ON minduel.privacy_request (account_id)
    WHERE type = 'DELETION'
      AND status IN ('REQUESTED', 'RESTRICTED', 'PROCESSING');

-- Supports per-account rate-limit checks for export/deletion intake.
CREATE INDEX idx_privacy_request_account_type_requested
    ON minduel.privacy_request (account_id, type, requested_at DESC);

CREATE INDEX idx_privacy_request_status_due
    ON minduel.privacy_request (status, due_at);

CREATE TABLE minduel.privacy_request_transition_audit (
    id uuid PRIMARY KEY,
    privacy_request_id uuid NOT NULL,
    account_id uuid NOT NULL,
    from_status varchar(30) NULL,
    to_status varchar(30) NOT NULL,
    transitioned_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version_after bigint NOT NULL,
    CONSTRAINT fk_privacy_request_transition_request
        FOREIGN KEY (privacy_request_id) REFERENCES minduel.privacy_request (id) ON DELETE RESTRICT,
    CONSTRAINT fk_privacy_request_transition_account
        FOREIGN KEY (account_id) REFERENCES minduel.account (id) ON DELETE RESTRICT
);

CREATE INDEX idx_privacy_request_transition_request_time
    ON minduel.privacy_request_transition_audit (privacy_request_id, transitioned_at DESC);

CREATE OR REPLACE FUNCTION minduel.audit_privacy_request_transition()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        INSERT INTO minduel.privacy_request_transition_audit (
            id, privacy_request_id, account_id, from_status, to_status, version_after
        ) VALUES (
            gen_random_uuid(), NEW.id, NEW.account_id, NULL, NEW.status, NEW.version
        );
        RETURN NEW;
    END IF;
    IF NEW.status IS DISTINCT FROM OLD.status OR NEW.version IS DISTINCT FROM OLD.version THEN
        INSERT INTO minduel.privacy_request_transition_audit (
            id, privacy_request_id, account_id, from_status, to_status, version_after
        ) VALUES (
            gen_random_uuid(), NEW.id, NEW.account_id, OLD.status, NEW.status, NEW.version
        );
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_privacy_request_transition_audit
AFTER INSERT OR UPDATE ON minduel.privacy_request
FOR EACH ROW EXECUTE FUNCTION minduel.audit_privacy_request_transition();
