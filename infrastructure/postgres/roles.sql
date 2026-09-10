-- Minduel production role capabilities. Authentication secrets and LOGIN are
-- provisioned by the deployment secret manager, never stored in this file.
DO $roles$
DECLARE
    role_name text;
BEGIN
    FOREACH role_name IN ARRAY ARRAY[
        'minduel_migrator',
        'minduel_app',
        'minduel_readonly',
        'minduel_moderation',
        'minduel_privacy_job',
        'minduel_analytics'
    ]
    LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = role_name) THEN
            EXECUTE format('CREATE ROLE %I NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION', role_name);
        END IF;
    END LOOP;
END;
$roles$;

REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO minduel_migrator, minduel_app, minduel_readonly,
    minduel_moderation, minduel_privacy_job, minduel_analytics;
REVOKE ALL ON SCHEMA minduel FROM PUBLIC;

DO $database_grants$
BEGIN
    EXECUTE format(
        'GRANT CONNECT ON DATABASE %I TO minduel_migrator, minduel_app, minduel_readonly, minduel_moderation, minduel_privacy_job, minduel_analytics',
        current_database()
    );
END;
$database_grants$;

GRANT USAGE, CREATE ON SCHEMA minduel TO minduel_migrator;
GRANT USAGE ON SCHEMA minduel TO minduel_app, minduel_readonly,
    minduel_moderation, minduel_privacy_job, minduel_analytics;

-- Existing objects. Deployments run this grant section after migrations.
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA minduel TO minduel_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA minduel TO minduel_app;

-- Sensitive operational domains are available only through the bounded views
-- installed by V151. Reapplying this idempotent role policy after migrations
-- must not restore access revoked by that migration.
-- The same policy is also applied before Flyway on startup, so fresh databases
-- must tolerate these relations not having been created yet.
DO $sensitive_table_grants$
BEGIN
    IF to_regclass('minduel.deletion_tombstone') IS NOT NULL THEN
        REVOKE ALL ON TABLE minduel.deletion_tombstone FROM minduel_app;
    END IF;
    IF to_regclass('minduel.legal_hold') IS NOT NULL THEN
        REVOKE ALL ON TABLE minduel.legal_hold FROM minduel_app;
    END IF;
    IF to_regclass('minduel.legal_hold_audit') IS NOT NULL THEN
        REVOKE ALL ON TABLE minduel.legal_hold_audit FROM minduel_app;
    END IF;
    IF to_regclass('minduel.audit_event') IS NOT NULL THEN
        REVOKE ALL ON TABLE minduel.audit_event FROM minduel_app;
    END IF;
END;
$sensitive_table_grants$;

-- Moderation and privacy access is narrowed further with table grants in the
-- migrations that introduce their bounded projections. No blanket table grant
-- is intentionally made here.

-- Future objects created by the migrator inherit only the required baseline.
ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator IN SCHEMA minduel
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO minduel_app;
ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator IN SCHEMA minduel
    GRANT USAGE, SELECT ON SEQUENCES TO minduel_app;
