import importlib.util
from pathlib import Path

import pytest


SCRIPT = Path(__file__).with_name("verify-database-migrations.py")
SPEC = importlib.util.spec_from_file_location("verify_database_migrations", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(MODULE)


def migration(root: Path, module: str, name: str, sql: str) -> None:
    path = root / "backend" / module / "src" / "main" / "resources" / "db" / "migration" / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(sql, encoding="utf-8")


def test_inventory_rejects_duplicate_versions_across_modules(tmp_path: Path) -> None:
    migration(tmp_path, "identity", "V011__account.sql", "select 1;\n")
    migration(tmp_path, "profile", "V011__profile.sql", "select 2;\n")

    with pytest.raises(ValueError, match="duplicate Flyway version V011"):
        MODULE.inventory(tmp_path)


def test_checksum_manifest_detects_changed_applied_migration(tmp_path: Path) -> None:
    migration(tmp_path, "identity", "V011__account.sql", "select 1;\n")
    records = MODULE.inventory(tmp_path)
    manifest = tmp_path / "migration-checksums.json"
    manifest.write_text(MODULE.render_manifest(records), encoding="utf-8")
    migration(tmp_path, "identity", "V011__account.sql", "select 2;\n")

    with pytest.raises(ValueError, match="version/checksum changed"):
        MODULE.verify(MODULE.inventory(tmp_path), manifest)


def test_checksum_normalization_is_cross_platform(tmp_path: Path) -> None:
    path = tmp_path / "migration.sql"
    path.write_bytes(b"select 1;\r\n")
    windows_hash = MODULE.normalized_sha256(path)
    path.write_bytes(b"select 1;\n")

    assert MODULE.normalized_sha256(path) == windows_hash
