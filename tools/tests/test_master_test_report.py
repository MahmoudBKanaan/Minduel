"""Unit tests for master test report generator (ticket 2176)."""

from __future__ import annotations

import importlib.util
import json
from pathlib import Path

import pytest

MOD_PATH = Path(__file__).resolve().parent / "generate_master_test_report.py"


def _load():
    spec = importlib.util.spec_from_file_location("generate_master_test_report", MOD_PATH)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def mod():
    return _load()


def test_requirement_mapping_from_catalogue(mod):
    catalogue = {
        "tests": [
            {"id": "TST-A", "requirements": ["FR-001", "NFR-033"]},
            {"id": "TST-B", "requirements": ["FR-001"]},
            {"id": "TST-C", "requirements": []},
        ]
    }
    mapping = mod.requirement_mapping_from_catalogue(catalogue)
    assert mapping["FR-001"] == ["TST-A", "TST-B"]
    assert mapping["NFR-033"] == ["TST-A"]


def test_master_report_contains_required_sections(mod):
    report = mod.build_master_report(
        build={"id": "build-1", "commit": "abc"},
        config={"versions_baseline": "x"},
        dataset={"id": "synthetic-en-ar-v1", "path": "datasets/synthetic"},
        environment={"name": "ci"},
        outcomes=[{"suite_id": "SUITE-UNIT", "status": "passed"}],
        coverage={"line": 0.9},
        defects={"unresolved": {"critical": 0}},
        requirement_mapping={"FR-001": ["TST-A"]},
        flake_evaluation={"release_ok": True, "flake_rate": 0.0},
        release_gates={"overall_status": "NOT_READY"},
        timestamp_utc="2026-07-26T12:00:00Z",
    )
    for key in (
        "build",
        "config",
        "dataset",
        "environment",
        "timestamp_utc",
        "outcomes",
        "coverage",
        "defects",
        "requirement_mapping",
        "approval",
        "release_recommendation",
    ):
        assert key in report
    assert report["timestamp_utc"] == "2026-07-26T12:00:00Z"
    assert report["knowledge_base"]["section"].startswith("31.7")
    assert report["evidence_completeness"]["complete"] is True
    # Gates still NOT_READY => HOLD
    assert report["release_recommendation"] == "HOLD"


def test_empty_outcomes_hold(mod):
    report = mod.build_master_report(
        build={"id": "b"},
        config={"a": 1},
        dataset={"id": "d", "path": "p"},
        environment={"name": "ci"},
        outcomes=[],
        coverage={},
        defects={},
        requirement_mapping={"FR-001": ["T"]},
        flake_evaluation=None,
        release_gates={"overall_status": "READY"},
    )
    assert report["release_recommendation"] == "HOLD"


def test_flake_failure_forces_hold(mod):
    report = mod.build_master_report(
        build={"id": "b", "commit": "c"},
        config={"a": 1},
        dataset={"id": "d", "path": "p"},
        environment={"name": "ci"},
        outcomes=[{"suite_id": "SUITE-UNIT", "status": "passed"}],
        coverage={},
        defects={},
        requirement_mapping={"FR-001": ["T"]},
        flake_evaluation={"release_ok": False, "flake_rate": 0.01},
        release_gates={"overall_status": "READY"},
    )
    assert report["release_recommendation"] == "HOLD"


def test_generate_from_defaults_and_write(mod, tmp_path: Path):
    report = mod.generate_from_defaults(
        build_overlay={"id": "local-dev", "commit": "deadbeef"},
        timestamp_utc="2026-07-26T00:00:00Z",
    )
    assert report["build"]["id"] == "local-dev"
    assert "config" in report
    assert report["dataset"]["languages"] == ["en", "ar"]
    out = tmp_path / "master-test-report.json"
    out.write_text(json.dumps(report), encoding="utf-8")
    loaded = json.loads(out.read_text(encoding="utf-8"))
    assert loaded["control_id"] == "MINDUEL-MASTER-TEST-REPORT"


def test_cli_writes_report(mod, tmp_path: Path):
    out = tmp_path / "report.json"
    assert mod.main(["--out", str(out), "--timestamp-utc", "2026-07-26T01:00:00Z"]) == 0
    data = json.loads(out.read_text(encoding="utf-8"))
    assert data["timestamp_utc"] == "2026-07-26T01:00:00Z"
    assert "requirement_mapping" in data
