-- Profile changes append only their own bounded audit events. No base-table access is granted.
CREATE OR REPLACE FUNCTION minduel.append_profile_audit_event(
    event_correlation_id uuid, participant_id uuid, event_action text,
    profile_id uuid, profile_version bigint
)
RETURNS boolean
LANGUAGE plpgsql VOLATILE SECURITY DEFINER
SET search_path = pg_catalog, minduel
AS $$
BEGIN
    IF participant_id IS NULL OR profile_id IS DISTINCT FROM participant_id
       OR event_action NOT IN ('profile.patch', 'profile.alias.change')
       OR event_action IS NULL OR event_correlation_id IS NULL
       OR (event_action = 'profile.patch' AND COALESCE(profile_version, 0) < 1) THEN
        RAISE EXCEPTION 'Invalid profile audit event' USING ERRCODE = '22023';
    END IF;
    INSERT INTO minduel.audit_event (
        id, actor_type, actor_id, action, object_type, object_id,
        purpose, outcome, correlation_id, metadata, occurred_at
    ) VALUES (
        gen_random_uuid(), 'PARTICIPANT', participant_id, event_action, 'participant_profile', profile_id,
        'participant-profile', 'SUCCESS', event_correlation_id,
        CASE WHEN event_action = 'profile.patch' THEN jsonb_build_object('version', profile_version::text)
             ELSE jsonb_build_object('reason', 'USER_CHANGE') END,
        clock_timestamp()
    );
    RETURN true;
END
$$;
REVOKE ALL ON FUNCTION minduel.append_profile_audit_event(uuid,uuid,text,uuid,bigint) FROM PUBLIC;
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='minduel_app') THEN
        GRANT EXECUTE ON FUNCTION minduel.append_profile_audit_event(uuid,uuid,text,uuid,bigint) TO minduel_app;
    END IF;
END $$;
