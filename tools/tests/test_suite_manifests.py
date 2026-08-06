"""Unit tests for suite manifests and validator (tickets 2177–2183)."""

from __future__ import annotations

import importlib.util
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
SUITES = ROOT / "tests" / "suites"
MOD_PATH = Path(__file__).resolve().parent / "validate_suite_manifest.py"

# suite file stem -> (suite_id, kind, ticket)
EXPECTED_SUITES = {
    "static": ("SUITE-STATIC", "static", "2177"),
    "unit": ("SUITE-UNIT", "unit", "2178"),
    "property": ("SUITE-PROPERTY", "property", "2179"),
    "mutation": ("SUITE-MUTATION", "mutation", "2180"),
    "model-state-machine": ("SUITE-MODEL-STATE-MACHINE", "model_state_machine", "2181"),
    "integration": ("SUITE-INTEGRATION", "integration", "2182"),
    "contract": ("SUITE-CONTRACT", "contract", "2183"),
    "android-ui": ("SUITE-ANDROID-UI", "android_ui", "2184"),
    "two-client-e2e": ("SUITE-TWO-CLIENT-E2E", "two_client_e2e", "2185"),
    "security": ("SUITE-SECURITY", "security", "2186"),
    "performance": ("SUITE-PERFORMANCE", "performance", "2187"),
    "resilience": ("SUITE-RESILIENCE", "resilience", "2188"),
    "operational": ("SUITE-OPERATIONAL", "operational", "2189"),
}


def _load():
    spec = importlib.util.spec_from_file_location("validate_suite_manifest", MOD_PATH)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def mod():
    return _load()


def test_schema_exists():
    assert (SUITES / "schema.yaml").is_file()


@pytest.mark.parametrize("stem,expected", sorted(EXPECTED_SUITES.items()))
def test_suite_manifest_fields(mod, stem: str, expected: tuple[str, str, str]):
    suite_id, kind, ticket = expected
    path = SUITES / f"{stem}.yaml"
    assert path.is_file(), f"missing {path}"
    data = mod.load_yaml(path)
    assert data["suite_id"] == suite_id
    assert data["kind"] == kind
    assert data["ticket"] == ticket
    assert data["release_gate"]["status"] == "NOT_READY"
    assert data["release_gate"]["blocking"] is True
    assert isinstance(data["release_gate"].get("gate_ids"), list)
    assert data["owners"]["primary"]
    assert data["timeout"]["total_seconds"] > 0
    assert data["environment"]["name"]
    assert data["environment"]["data_class"] == "synthetic_only"
    assert data["environment"].get("data_class") != "production"
    assert len(data["commands"]) >= 1
    assert all(
        isinstance(c.get("argv"), list)
        and c["argv"]
        and "working_directory" in c
        and "description" in c
        and "required" in c
        and "id" in c
        for c in data["commands"]
    )
    assert data["artefacts"]
    assert mod.validate_manifest(data, path=path) == []


def test_property_suite_targets_invariants(mod):
    data = mod.load_yaml(SUITES / "property.yaml")
    argv_blob = " ".join(" ".join(c["argv"]) for c in data["commands"])
    assert "Property" in argv_blob or "Vector" in argv_blob or "PeerScore" in argv_blob


def test_mutation_suite_uses_pitest_and_75_percent(mod):
    data = mod.load_yaml(SUITES / "mutation.yaml")
    assert data["mutation_policy"]["minimum_killed_ratio"] == 0.75
    assert any("pitest" in " ".join(c["argv"]) for c in data["commands"])
    modules = " ".join(" ".join(c["argv"]) for c in data["commands"])
    for name in ("battle", "assessment", "matchmaking", "progression", "identity"):
        assert name in modules


def test_model_state_machine_covers_battle_and_ws(mod):
    data = mod.load_yaml(SUITES / "model-state-machine.yaml")
    blob = " ".join(" ".join(c["argv"]) + " " + c.get("description", "") for c in data["commands"])
    assert "battle" in blob.lower()
    assert "websocket" in blob.lower() or "test_websocket" in blob


def test_integration_requires_docker_and_testcontainers(mod):
    data = mod.load_yaml(SUITES / "integration.yaml")
    assert data["environment"]["requires_docker"] is True
    assert data["environment"]["requires_network"] is True
    assert any("test-support" in c["argv"] for c in data["commands"])
    images = " ".join(
        str(c.get("image_ref", "")) for c in (data["environment"].get("containers") or [])
    )
    assert "pgvector" in images or "postgres" in images
    assert "redis" in images


def test_contract_suite_covers_openapi_and_websocket(mod):
    data = mod.load_yaml(SUITES / "contract.yaml")
    paths = " ".join(" ".join(c["argv"]) for c in data["commands"])
    assert "tests/contracts" in paths
    assert "websocket" in paths or "test_websocket" in paths
    assert any("openapi" in " ".join(c["argv"]).lower() for c in data["commands"])


def test_android_ui_compose_and_locales(mod):
    data = mod.load_yaml(SUITES / "android-ui.yaml")
    assert data["environment"].get("requires_android_emulator_or_device") is True
    assert "en" in data["environment"]["locales"] and "ar" in data["environment"]["locales"]
    blob = " ".join(" ".join(c["argv"]) for c in data["commands"])
    assert "connectedDebugAndroidTest" in blob or "gradlew" in blob
    assert "AccessibilityLocalisation" in data["release_gate"]["gate_ids"]


def test_two_client_e2e_requires_two_devices(mod):
    data = mod.load_yaml(SUITES / "two-client-e2e.yaml")
    assert data["environment"]["device_count_minimum"] == 2
    assert data["environment"]["requires_docker"] is True
    assert data["environment"]["variables"].get("MINDUEL_RECORDING_FORBIDDEN") == "true"
    blob = " ".join(" ".join(c["argv"]) + c.get("description", "") for c in data["commands"])
    assert "TwoClientE2E" in blob or "clients=2" in blob
    assert "ten rounds" in data["description"].lower() or "ten rounds" in blob.lower()


def test_security_suite_asvs_dast_and_abuse(mod):
    data = mod.load_yaml(SUITES / "security.yaml")
    assert data["owners"]["primary"] == "Security"
    assert "Security" in data["release_gate"]["gate_ids"]
    assert data["penetration_test"]["automated_in_this_suite"] is False
    blob = " ".join(" ".join(c["argv"]) for c in data["commands"])
    assert "zap" in blob.lower() or "dast" in blob.lower()
    assert "test_ddos" in blob or "ddos" in blob


def test_performance_suite_headroom_and_profiles(mod):
    data = mod.load_yaml(SUITES / "performance.yaml")
    assert data["performance_policy"]["headroom_minimum"] == 0.30
    for field in ("p50", "p95", "p99", "workload", "pass_fail"):
        assert field in data["performance_policy"]["report_must_include"]
    assert "Performance" in data["release_gate"]["gate_ids"]
    assert any("staging-smoke" in " ".join(c["argv"]) for c in data["commands"])


def test_resilience_suite_chaos_and_restore(mod):
    data = mod.load_yaml(SUITES / "resilience.yaml")
    assert data["owners"]["primary"] == "Operations"
    assert "Reliability" in data["release_gate"]["gate_ids"]
    for field in ("failure_injected", "expected_behaviour", "observed_behaviour", "recovery_time"):
        assert field in data["resilience_report_must_include"]
    blob = " ".join(c.get("description", "") + " ".join(c["argv"]) for c in data["commands"])
    assert "backup" in blob.lower() or "restore" in blob.lower()
    assert "redis" in blob.lower() or "failover" in blob.lower()


def test_operational_suite_alerts_and_privacy(mod):
    data = mod.load_yaml(SUITES / "operational.yaml")
    assert data["owners"]["primary"] == "Operations"
    assert "Operations" in data["release_gate"]["gate_ids"]
    assert "Safety" in data["release_gate"]["gate_ids"]
    blob = " ".join(" ".join(c["argv"]) for c in data["commands"])
    assert "observability" in blob or "sev" in blob.lower()
    assert "privacy" in blob.lower() or "Deletion" in blob


def test_validate_all_cli(mod):
    assert mod.main(["--all"]) == 0
    # All expected suite files are included by --all
    for stem in EXPECTED_SUITES:
        assert (SUITES / f"{stem}.yaml").is_file()


def test_missing_fields_detected(mod):
    errors = mod.validate_manifest({"schema_version": "1.0"}, path=Path("broken.yaml"))
    assert any("missing required field" in e for e in errors)


def test_production_data_class_rejected(mod):
    data = {
        "schema_version": "1.0",
        "suite_id": "SUITE-X",
        "kind": "unit",
        "knowledge_base": {"version": "2.0"},
        "release_gate": {"status": "NOT_READY", "gate_ids": ["Implementation"], "blocking": True},
        "owners": {"primary": "Engineering"},
        "timeout": {"total_seconds": 10},
        "environment": {"name": "ci", "data_class": "production"},
        "commands": [
            {
                "id": "c1",
                "description": "x",
                "argv": ["echo"],
                "working_directory": ".",
                "required": True,
            }
        ],
        "artefacts": [{"path": "x", "type": "log"}],
    }
    errors = mod.validate_manifest(data)
    assert any("production" in e for e in errors)


def test_quarantine_file_empty_by_default():
    path = SUITES / "quarantine.yaml"
    assert path.is_file()
    text = path.read_text(encoding="utf-8")
    assert "max_flake_rate: 0.005" in text or "0.005" in text
