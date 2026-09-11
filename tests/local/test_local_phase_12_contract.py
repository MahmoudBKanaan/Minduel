from __future__ import annotations

import importlib.util
from pathlib import Path
import sys


ROOT = Path(__file__).resolve().parents[2]
RUNBOOKS = (
    "local-api-outage.md",
    "local-redis-loss.md",
    "local-postgresql-restore.md",
    "local-livekit-turn-failure.md",
    "local-bad-migration.md",
    "local-stuck-queue.md",
    "local-expired-certificate.md",
    "local-failed-build.md",
)


def _load_local_stack():
    scripts = ROOT / "scripts"
    sys.path.insert(0, str(scripts))
    spec = importlib.util.spec_from_file_location("phase12_local_stack", scripts / "local_stack.py")
    module = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(module)
    return module


def test_status_command_emits_json_and_strict_failure(monkeypatch, capsys) -> None:
    module = _load_local_stack()
    report = {
        "profile": "emulator",
        "containers": {},
        "healthyContainers": 11,
        "expectedContainers": 12,
        "backendReadiness": "UNREACHABLE",
    }
    monkeypatch.setattr(module, "environment", lambda: {"MINDUEL_NETWORK_PROFILE": "emulator"})
    monkeypatch.setattr(module, "local_status", lambda values: report)

    assert module.main(["status", "--json", "--strict"]) == 2
    assert '"backendReadiness": "UNREACHABLE"' in capsys.readouterr().out


def test_status_accepts_compose_array_object_and_json_lines() -> None:
    module = _load_local_stack()
    one = {"Service": "postgres", "State": "running"}
    two = {"Service": "redis", "State": "running"}
    assert module.parse_compose_records("") == []
    assert module.parse_compose_records(__import__("json").dumps(one)) == [one]
    assert module.parse_compose_records(__import__("json").dumps([one, two])) == [one, two]
    lines = __import__("json").dumps(one) + "\n" + __import__("json").dumps(two)
    assert module.parse_compose_records(lines) == [one, two]


def test_status_uses_authoritative_sources_and_safe_error_summary() -> None:
    implementation = (ROOT / "scripts" / "local_stack.py").read_text(encoding="utf-8")
    for required in (
        "flyway_schema_history",
        "local_seed_manifest",
        "minduel:ws:session:*",
        "minduel.battle",
        "livekit.RoomService/ListRooms",
        '"logs", "--since", "10m"',
        '"recentErrors10m"',
    ):
        assert required in implementation
    assert 'report["recentErrors10m"]' in implementation
    assert "logs.stdout" not in implementation.split('report["recentErrors10m"]', 1)[1]


def test_local_runbooks_have_detection_recovery_and_verification_commands() -> None:
    for name in RUNBOOKS:
        text = (ROOT / "docs" / "runbooks" / name).read_text(encoding="utf-8")
        lowered = text.lower()
        assert "detect" in lowered
        assert "diagnos" in lowered
        assert "recover" in lowered
        assert "verify" in lowered
        assert "local_stack.py status" in text

    phase = (ROOT / "docs" / "operations" / "local-phase-12.md").read_text(encoding="utf-8")
    assert all(name in phase for name in RUNBOOKS)
    assert "local operation only" in phase
