-- The runtime role cannot access the append-only audit relation directly. These
-- objects expose only the capabilities required by governed admin workflows.
CREATE OR REPLACE FUNCTION minduel.append_staff_audit_event(
    event_id uuid,
    staff_actor_id uuid,
    event_action varchar,
    event_object_type varchar,
    event_object_id uuid,
    event_purpose varchar,
    event_outcome varchar,
    event_correlation_id uuid,
    event_metadata jsonb,
    event_occurred_at timestamptz
)
RETURNS boolean
LANGUAGE plpgsql
VOLATILE
SECURITY DEFINER
SET search_path = pg_catalog, minduel
AS $$
BEGIN
    INSERT INTO minduel.audit_event (
        id, actor_type, actor_id, action, object_type, object_id,
        purpose, outcome, correlation_id, metadata, occurred_at
    ) VALUES (
        event_id, 'STAFF', staff_actor_id, event_action, event_object_type,
        event_object_id, event_purpose, event_outcome, event_correlation_id,
        event_metadata, event_occurred_at
    );
    RETURN true;
END
$$;

REVOKE ALL ON FUNCTION minduel.append_staff_audit_event(
    uuid, uuid, varchar, varchar, uuid, varchar, varchar, uuid, jsonb, timestamptz
) FROM PUBLIC;

CREATE OR REPLACE VIEW minduel.admin_audit_event
WITH (security_barrier = true)
AS
SELECT id, actor_type, actor_id, action, object_type, object_id,
       purpose, outcome, correlation_id, metadata, occurred_at
  FROM minduel.audit_event;

REVOKE ALL ON minduel.admin_audit_event FROM PUBLIC;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        GRANT EXECUTE ON FUNCTION minduel.append_staff_audit_event(
            uuid, uuid, varchar, varchar, uuid, varchar, varchar, uuid, jsonb, timestamptz
        ) TO minduel_app;
        GRANT SELECT ON minduel.admin_audit_event TO minduel_app;
    END IF;
END
$$;
