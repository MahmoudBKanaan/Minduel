-- Least-privilege role and ownership prerequisites. Generated local LOGIN
-- passwords are applied separately by 003_local_login_roles.sql.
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
            EXECUTE format(
                'CREATE ROLE %I NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION',
                role_name
            );
        END IF;
    END LOOP;
END;
$roles$;

REVOKE ALL ON SCHEMA public FROM PUBLIC;
-- Extensions are installed in public. Roles may resolve their types/functions
-- (notably pgvector) but cannot create objects in the schema.
GRANT USAGE ON SCHEMA public TO minduel_migrator, minduel_app, minduel_readonly,
    minduel_moderation, minduel_privacy_job, minduel_analytics;

DO $database_grants$
BEGIN
    EXECUTE format(
        'ALTER DATABASE %I OWNER TO minduel_migrator',
        current_database()
    );
    EXECUTE format(
        'GRANT CONNECT, CREATE ON DATABASE %I TO minduel_migrator',
        current_database()
    );
    EXECUTE format(
        'GRANT CONNECT ON DATABASE %I TO minduel_app, minduel_readonly, minduel_moderation, minduel_privacy_job, minduel_analytics',
        current_database()
    );
END;
$database_grants$;

-- The empty schema is an infrastructure prerequisite. Flyway remains the sole
-- authority for every application object created inside it.
CREATE SCHEMA IF NOT EXISTS minduel AUTHORIZATION minduel_migrator;
ALTER SCHEMA minduel OWNER TO minduel_migrator;
REVOKE ALL ON SCHEMA minduel FROM PUBLIC;
GRANT USAGE ON SCHEMA minduel TO minduel_app, minduel_readonly,
    minduel_moderation, minduel_privacy_job, minduel_analytics;
GRANT USAGE, CREATE ON SCHEMA minduel TO minduel_migrator;

-- Older local volumes may contain application relations created by the former
-- single owner. Transfer only relations inside the application schema so the
-- dedicated Flyway role can evolve them without broad superuser privileges.
DO $relation_ownership$
DECLARE
    relation record;
    object_kind text;
BEGIN
    FOR relation IN
        SELECT c.relname, c.relkind
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = 'minduel'
          AND c.relkind IN ('r', 'p', 'S', 'v', 'm', 'f')
          AND pg_get_userbyid(c.relowner) <> 'minduel_migrator'
    LOOP
        object_kind := CASE relation.relkind
            WHEN 'S' THEN 'SEQUENCE'
            WHEN 'v' THEN 'VIEW'
            WHEN 'm' THEN 'MATERIALIZED VIEW'
            WHEN 'f' THEN 'FOREIGN TABLE'
            ELSE 'TABLE'
        END;
        EXECUTE format(
            'ALTER %s minduel.%I OWNER TO minduel_migrator',
            object_kind,
            relation.relname
        );
    END LOOP;
END;
$relation_ownership$;

-- Functions are schema objects with independent ownership. Reused local
-- volumes can therefore have migrator-owned tables but functions still owned
-- by the former bootstrap role, which prevents CREATE OR REPLACE migrations.
DO $routine_ownership$
DECLARE
    routine record;
    object_kind text;
BEGIN
    FOR routine IN
        SELECT p.proname,
               p.prokind,
               pg_get_function_identity_arguments(p.oid) AS identity_arguments
        FROM pg_proc p
        JOIN pg_namespace n ON n.oid = p.pronamespace
        WHERE n.nspname = 'minduel'
          AND p.prokind IN ('f', 'p')
          AND pg_get_userbyid(p.proowner) <> 'minduel_migrator'
    LOOP
        object_kind := CASE routine.prokind
            WHEN 'p' THEN 'PROCEDURE'
            ELSE 'FUNCTION'
        END;
        EXECUTE format(
            'ALTER %s minduel.%I(%s) OWNER TO minduel_migrator',
            object_kind,
            routine.proname,
            routine.identity_arguments
        );
    END LOOP;
END;
$routine_ownership$;

-- Reconcile volumes originally initialized before the dedicated migrator role.
-- Flyway creates its control table in public unless configured otherwise; only
-- the migrator may own or access it, while the runtime role receives no grant.
DO $flyway_history$
BEGIN
    IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
        ALTER TABLE public.flyway_schema_history OWNER TO minduel_migrator;
        REVOKE ALL ON TABLE public.flyway_schema_history FROM PUBLIC;
        GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.flyway_schema_history TO minduel_migrator;
    END IF;
END;
$flyway_history$;

-- These defaults are installed before Flyway so the runtime pool can validate
-- and use newly migrated objects without receiving schema ownership or DDL rights.
ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator IN SCHEMA minduel
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO minduel_app;
ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator IN SCHEMA minduel
    GRANT USAGE, SELECT ON SEQUENCES TO minduel_app;
