-- The runtime role must not read legal-hold records directly. Retention only needs a
-- narrowly scoped boolean decision for a report at a particular instant.
CREATE OR REPLACE FUNCTION minduel.report_is_legally_held(report_id uuid, evaluated_at timestamptz)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, minduel
AS $$
    SELECT EXISTS (
        SELECT 1
          FROM minduel.legal_hold h
         WHERE h.status = 'ACTIVE'
           AND h.starts_at <= evaluated_at
           AND h.expires_at > evaluated_at
           AND (
               report_id::text = ANY(h.scope)
               OR ('REPORT:' || report_id::text) = ANY(h.scope)
           )
    )
$$;

REVOKE ALL ON FUNCTION minduel.report_is_legally_held(uuid, timestamptz) FROM PUBLIC;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        GRANT EXECUTE ON FUNCTION minduel.report_is_legally_held(uuid, timestamptz) TO minduel_app;
    END IF;
END
$$;
