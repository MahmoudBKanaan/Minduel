CREATE OR REPLACE FUNCTION minduel.append_deletion_tombstone(
    p_id uuid,
    p_account_hash bytea,
    p_source_request_id uuid,
    p_created_at timestamptz,
    p_expires_at timestamptz,
    p_reason text
) RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, minduel
AS $$
BEGIN
    IF p_id IS NULL OR p_account_hash IS NULL OR octet_length(p_account_hash) < 16
       OR p_source_request_id IS NULL OR p_created_at IS NULL
       OR length(btrim(p_reason)) NOT BETWEEN 1 AND 40
       OR (p_expires_at IS NOT NULL AND p_expires_at < p_created_at) THEN
        RAISE EXCEPTION 'invalid deletion tombstone' USING ERRCODE = '22023';
    END IF;

    INSERT INTO minduel.deletion_tombstone (
        id, account_hash, source_request_id, created_at, expires_at, reason
    ) VALUES (
        p_id, p_account_hash, p_source_request_id, p_created_at, p_expires_at, p_reason
    );
    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION minduel.append_deletion_tombstone(
    uuid, bytea, uuid, timestamptz, timestamptz, text
) FROM PUBLIC;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'minduel_app') THEN
        GRANT EXECUTE ON FUNCTION minduel.append_deletion_tombstone(
            uuid, bytea, uuid, timestamptz, timestamptz, text
        ) TO minduel_app;
    END IF;
END;
$$;
