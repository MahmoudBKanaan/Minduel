from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[2]
ROLES_SQL = ROOT / "infrastructure" / "postgres" / "roles.sql"
PRE_MIGRATION_ROLES_SQL = ROOT / "infrastructure" / "postgres" / "init" / "002_roles.sql"
LOCAL_LOGIN_ROLES_SQL = ROOT / "infrastructure" / "postgres" / "init" / "003_local_login_roles.sql"
EXPECTED_ROLES = {
    "minduel_migrator",
    "minduel_app",
    "minduel_readonly",
    "minduel_moderation",
    "minduel_privacy_job",
    "minduel_analytics",
}


def test_all_database_roles_are_declared_without_elevated_capabilities() -> None:
    sql = ROLES_SQL.read_text(encoding="utf-8")

    assert all(role in sql for role in EXPECTED_ROLES)
    assert "NOLOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOREPLICATION" in sql
    assert not re.search(r"(?i)\b(superuser|createdb|createrole|replication)\b", _create_role_capabilities(sql))


def test_public_access_is_revoked_and_privileged_jobs_have_no_blanket_grants() -> None:
    sql = ROLES_SQL.read_text(encoding="utf-8")

    assert "REVOKE ALL ON SCHEMA public FROM PUBLIC" in sql
    assert "REVOKE ALL ON SCHEMA minduel FROM PUBLIC" in sql
    assert "GRANT CONNECT ON DATABASE %I" in sql
    assert "current_database()" in sql
    blanket_grants = re.findall(
        r"GRANT\s+.+?\s+ON\s+ALL\s+TABLES.+?\s+TO\s+(.+?);", sql, re.I | re.S
    )
    joined = " ".join(blanket_grants)
    assert "minduel_moderation" not in joined
    assert "minduel_privacy_job" not in joined


def test_application_and_read_roles_receive_only_documented_baselines() -> None:
    sql = " ".join(ROLES_SQL.read_text(encoding="utf-8").split())

    assert "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA minduel TO minduel_app" in sql
    assert "GRANT SELECT ON ALL TABLES IN SCHEMA minduel TO minduel_readonly, minduel_analytics" not in sql
    assert "REVOKE ALL ON TABLE minduel.deletion_tombstone FROM minduel_app" in sql
    assert "REVOKE ALL ON TABLE minduel.audit_event FROM minduel_app" in sql
    assert "ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator" in sql


def test_pre_migration_setup_gives_only_the_migrator_schema_creation_rights() -> None:
    sql = " ".join(PRE_MIGRATION_ROLES_SQL.read_text(encoding="utf-8").split())

    assert "CREATE SCHEMA IF NOT EXISTS minduel AUTHORIZATION minduel_migrator" in sql
    assert "ALTER DATABASE %I OWNER TO minduel_migrator" in sql
    assert "GRANT USAGE, CREATE ON SCHEMA minduel TO minduel_migrator" in sql
    assert "GRANT USAGE ON SCHEMA minduel TO minduel_app" in sql
    assert "GRANT USAGE, CREATE ON SCHEMA minduel TO minduel_app" not in sql
    assert "ALTER DEFAULT PRIVILEGES FOR ROLE minduel_migrator" in sql


def test_local_login_passwords_come_from_environment_and_are_never_committed() -> None:
    sql = LOCAL_LOGIN_ROLES_SQL.read_text(encoding="utf-8")

    assert "\\getenv migrator_password POSTGRES_MIGRATOR_PASSWORD" in sql
    assert "\\getenv runtime_password POSTGRES_RUNTIME_PASSWORD" in sql
    assert "ALTER ROLE minduel_migrator LOGIN" in sql
    assert "ALTER ROLE minduel_app LOGIN" in sql
    assert "synthetic-" not in sql and "local-" not in sql


def _create_role_capabilities(sql: str) -> str:
    match = re.search(r"CREATE ROLE %I (.+?)'", sql, re.I)
    assert match
    return match.group(1).replace("NOLOGIN", "").replace("NOSUPERUSER", "").replace(
        "NOCREATEDB", ""
    ).replace("NOCREATEROLE", "").replace("NOINHERIT", "").replace(
        "NOREPLICATION", ""
    )
