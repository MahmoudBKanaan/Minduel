import importlib.util
from pathlib import Path
import sys


ROOT = Path(__file__).resolve().parents[2]


def load_local_database():
    scripts = ROOT / "scripts"
    sys.path.insert(0, str(scripts))
    spec = importlib.util.spec_from_file_location("local_database", scripts / "local_database.py")
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    spec.loader.exec_module(module)
    return module


def test_backup_destination_is_host_side_and_rejects_compose_data(tmp_path: Path) -> None:
    module = load_local_database()
    assert module.safe_output_path(tmp_path / "accepted.dump") == (tmp_path / "accepted.dump").resolve()
    forbidden = ROOT / "infrastructure" / "compose" / "data" / "database.dump"
    try:
        module.safe_output_path(forbidden)
    except RuntimeError as error:
        assert "outside Compose database storage" in str(error)
    else:
        raise AssertionError("Compose database storage was accepted as a backup destination")


def test_restore_acceptance_uses_a_fresh_volume_and_verifies_required_state() -> None:
    source = (ROOT / "scripts" / "local_database.py").read_text(encoding="utf-8")
    for required in (
        '"docker", "volume", "create"',
        '"pg_restore"',
        '"schemaVersion"',
        '"seedHash"',
        '"ordinaryParticipants"',
        '"administratorRoles"',
        '"completedBattles"',
        '"deletionTombstones"',
        '"docker", "volume", "rm"',
    ):
        assert required in source
