-- Local role existence only. Passwords and LOGIN remain on the generated POSTGRES_USER.
-- Object grants are applied from ../roles.sql after Flyway creates the minduel schema.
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
