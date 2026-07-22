-- Privileged append-only audit trail. Partitioned by month (with a DEFAULT
-- partition for unmeasured ranges). Restricted: ordinary app roles have no DML.
-- Primary key includes occurred_at because PostgreSQL requires partition keys in unique indexes.
CREATE TABLE minduel.audit_event (
    id uuid NOT NULL,
    actor_type varchar(30) NOT NULL,
    actor_id uuid NULL,
    action varchar(100) NOT NULL,
    object_type varchar(80) NOT NULL,
    object_id uuid NULL,
    purpose varchar(100) NOT NULL,
    outcome varchar(30) NOT NULL,
    correlation_id uuid NOT NULL,
    metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
    occurred_at timestamptz NOT NULL,
    CONSTRAINT pk_audit_event PRIMARY KEY (id, occurred_at),
    CONSTRAINT ck_audit_event_actor_type CHECK (
        actor_type IN ('PARTICIPANT', 'STAFF', 'SYSTEM', 'PROCESSOR', 'ANONYMOUS')
    ),
    CONSTRAINT ck_audit_event_action CHECK (length(btrim(action)) BETWEEN 1 AND 100),
    CONSTRAINT ck_audit_event_object_type CHECK (length(btrim(object_type)) BETWEEN 1 AND 80),
    CONSTRAINT ck_audit_event_purpose CHECK (length(btrim(purpose)) BETWEEN 1 AND 100),
    CONSTRAINT ck_audit_event_outcome CHECK (
        outcome IN ('SUCCESS', 'FAILURE', 'DENIED', 'PARTIAL')
    ),
    CONSTRAINT ck_audit_event_metadata_object CHECK (jsonb_typeof(metadata) = 'object')
) PARTITION BY RANGE (occurred_at);

-- Measured baseline month from KB baseline date; DEFAULT catches other ranges until measured.
CREATE TABLE minduel.audit_event_y2026m07 PARTITION OF minduel.audit_event
    FOR VALUES FROM ('2026-07-01 00:00:00+00') TO ('2026-08-01 00:00:00+00');

CREATE TABLE minduel.audit_event_default PARTITION OF minduel.audit_event DEFAULT;

CREATE INDEX idx_audit_event_occurred_at
    ON minduel.audit_event (occurred_at DESC);

CREATE INDEX idx_audit_event_actor
    ON minduel.audit_event (actor_type, actor_id, occurred_at DESC);

CREATE INDEX idx_audit_event_object
    ON minduel.audit_event (object_type, object_id, occurred_at DESC);

CREATE INDEX idx_audit_event_correlation
    ON minduel.audit_event (correlation_id, occurred_at DESC);

CREATE OR REPLACE FUNCTION minduel.reject_audit_event_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'audit_event is append-only and restricted'
        USING ERRCODE = '23514';
END;
$$;

CREATE TRIGGER trg_audit_event_reject_update
    BEFORE UPDATE ON minduel.audit_event
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_audit_event_mutation();

CREATE TRIGGER trg_audit_event_reject_delete
    BEFORE DELETE ON minduel.audit_event
    FOR EACH ROW EXECUTE FUNCTION minduel.reject_audit_event_mutation();

COMMENT ON TABLE minduel.audit_event IS
    'Append-only restricted audit events; never exposed as an ordinary API resource.';

DO $restrict$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        REVOKE UPDATE, DELETE ON TABLE minduel.audit_event FROM minduel_app;
        REVOKE UPDATE, DELETE ON TABLE minduel.audit_event_y2026m07 FROM minduel_app;
        REVOKE UPDATE, DELETE ON TABLE minduel.audit_event_default FROM minduel_app;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_audit_reader') THEN
        GRANT SELECT ON TABLE minduel.audit_event TO minduel_audit_reader;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_audit_writer') THEN
        GRANT INSERT ON TABLE minduel.audit_event TO minduel_audit_writer;
    END IF;
END;
$restrict$;
