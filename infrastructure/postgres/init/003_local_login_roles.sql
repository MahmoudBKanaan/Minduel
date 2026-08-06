-- Local-only generated passwords are read from the container environment by psql.
-- No password value is stored in this repository or printed in command arguments.
\getenv migrator_password POSTGRES_MIGRATOR_PASSWORD
\getenv runtime_password POSTGRES_RUNTIME_PASSWORD

ALTER ROLE minduel_migrator LOGIN PASSWORD :'migrator_password';
ALTER ROLE minduel_app LOGIN PASSWORD :'runtime_password';
