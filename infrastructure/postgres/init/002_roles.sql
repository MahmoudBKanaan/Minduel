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

-- These defaults are installed before Flyway so the runtime pool can validate
-- and use newly migrated objects without receiving schema ownership or DDL rights.
ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator IN SCHEMA minduel
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO minduel_app;
ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator IN SCHEMA minduel
    GRANT USAGE, SELECT ON SEQUENCES TO minduel_app;
