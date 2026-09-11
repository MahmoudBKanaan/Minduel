CREATE OR REPLACE FUNCTION minduel.append_privacy_audit_event(
    p_id uuid,
    p_actor_id uuid,
    p_action text,
    p_object_id uuid,
    p_correlation_id uuid,
    p_metadata jsonb,
    p_occurred_at timestamptz
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, minduel
AS $$
BEGIN
    IF p_actor_id IS NULL OR p_object_id IS NULL OR p_correlation_id IS NULL
       OR length(btrim(p_action)) NOT BETWEEN 1 AND 100
       OR jsonb_typeof(p_metadata) <> 'object' THEN
        RAISE EXCEPTION 'invalid privacy audit event' USING ERRCODE = '22023';
    END IF;
    INSERT INTO minduel.audit_event (
        id, actor_type, actor_id, action, object_type, object_id,
        purpose, outcome, correlation_id, metadata, occurred_at
    ) VALUES (
        p_id, 'PARTICIPANT', p_actor_id, p_action, 'PRIVACY_REQUEST', p_object_id,
        'participant-privacy', 'SUCCESS', p_correlation_id, p_metadata, p_occurred_at
    );
    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION minduel.append_privacy_audit_event(
    uuid, uuid, text, uuid, uuid, jsonb, timestamptz
) FROM PUBLIC;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        GRANT EXECUTE ON FUNCTION minduel.append_privacy_audit_event(
            uuid, uuid, text, uuid, uuid, jsonb, timestamptz
        ) TO minduel_app;
    END IF;
END;
$$;
