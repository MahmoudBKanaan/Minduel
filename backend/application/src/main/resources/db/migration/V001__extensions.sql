-- Minduel database foundation. This migration is intentionally idempotent where
-- PostgreSQL supports it so local bootstrap and managed deployments agree.
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE SCHEMA IF NOT EXISTS minduel;

-- PostgreSQL stores timestamptz independently of the session zone. UTC makes
-- rendering, date truncation and text conversion deterministic for Minduel.
DO $database_default$
BEGIN
    EXECUTE format('ALTER DATABASE %I SET timezone TO %L', current_database(), 'UTC');
END;
$database_default$;
SET timezone TO 'UTC';

-- Mutable tables opt in with:
--   CREATE TRIGGER <table>_set_updated_at
--     BEFORE UPDATE ON minduel.<table>
--     FOR EACH ROW EXECUTE FUNCTION minduel.set_updated_at();
-- Never attach this trigger to immutable audit, consent, score, fairness or
-- result rows. Those records preserve the time and content originally written.
CREATE OR REPLACE FUNCTION minduel.set_updated_at()
RETURNS trigger
LANGUAGE plpgsql
AS $function$
BEGIN
    NEW.updated_at := CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$function$;

COMMENT ON FUNCTION minduel.set_updated_at() IS
    'Trigger function for mutable rows only; prohibited for audit, consent, score, fairness and result rows.';

-- Rolling-deployment convention: enum-like columns use named CHECK constraints,
-- never PostgreSQL enum types. Expand accepted values before deploying writers,
-- then contract obsolete values only after all readers and rows are compatible.
-- Example:
--   status text NOT NULL,
--   CONSTRAINT ck_example_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
