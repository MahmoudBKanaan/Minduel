"""Unit tests for non-performance catalogue runner and defect gate (ticket 2190)."""

from __future__ import annotations

import importlib.util
import json
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
MOD_PATH = Path(__file__).resolve().parent / "run_non_performance_catalogue.py"


def _load():
    import sys

    name = "run_non_performance_catalogue"
    spec = importlib.util.spec_from_file_location(name, MOD_PATH)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    # dataclasses need the module registered before exec (Python 3.13+).
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def mod():
    return _load()


def test_non_performance_list_excludes_performance(mod):
    assert "performance" not in mod.NON_PERFORMANCE_SUITE_STEMS
    assert "resilience" in mod.NON_PERFORMANCE_SUITE_STEMS
    assert "operational" in mod.NON_PERFORMANCE_SUITE_STEMS
    assert "static" in mod.NON_PERFORMANCE_SUITE_STEMS


def test_list_manifests_finds_resilience_and_operational(mod):
    paths = mod.list_non_performance_manifests()
    names = {p.name for p in paths}
    assert "resilience.yaml" in names
    assert "operational.yaml" in names
    assert "performance.yaml" not in names


def test_critical_defect_blocks_release(mod):
    defects = {"unresolved": {"critical": 1, "high": 0}, "items": []}
    risk = {"acceptances": []}
    result = mod.evaluate_defects_and_risk(defects, risk)
    assert result["release_ok"] is False
    assert any("critical" in e.lower() for e in result["errors"])


def test_high_without_acceptance_blocks(mod):
    defects = {"unresolved": {"critical": 0, "high": 1}, "items": []}
    risk = {"acceptances": []}
    result = mod.evaluate_defects_and_risk(defects, risk)
    assert result["release_ok"] is False
    assert any("high" in e.lower() for e in result["errors"])


def test_high_with_complete_multi_owner_acceptance_passes(mod):
    roles = list(mod.REQUIRED_RISK_ROLES)
    defects = {
        "unresolved": {"critical": 0, "high": 1},
        "items": [
            {
                "id": "DEF-1",
                "severity": "high",
                "status": "open",
                "risk_acceptance_id": "RA-1",
            }
        ],
    }
    risk = {
        "acceptances": [
            {
                "id": "RA-1",
                "severity": "high",
                "approvers": [
                    {
                        "role": r,
                        "identity": f"user-{r}",
                        "approved_at_utc": "2026-07-26T00:00:00Z",
                    }
                    for r in roles
                ],
            }
        ]
    }
    result = mod.evaluate_defects_and_risk(defects, risk)
    assert result["release_ok"] is True
    assert result["complete_high_acceptances"] == 1


def test_critical_risk_acceptance_always_rejected(mod):
    roles = list(mod.REQUIRED_RISK_ROLES)
    defects = {"unresolved": {"critical": 0, "high": 0}, "items": []}
    risk = {
        "acceptances": [
            {
                "id": "RA-BAD",
                "severity": "critical",
                "approvers": [
                    {
                        "role": r,
                        "identity": "x",
                        "approved_at_utc": "2026-07-26T00:00:00Z",
                    }
                    for r in roles
                ],
            }
        ]
    }
    result = mod.evaluate_defects_and_risk(defects, risk)
    assert result["release_ok"] is False
    assert any("critical" in e.lower() for e in result["errors"])


def test_null_defect_counts_fail(mod):
    defects = {"unresolved": {"critical": None, "high": None}}
    result = mod.evaluate_defects_and_risk(defects, {"acceptances": []})
    assert result["release_ok"] is False


def test_zero_defects_pass(mod):
    defects = {"unresolved": {"critical": 0, "high": 0, "medium": 0, "low": 0}, "items": []}
    result = mod.evaluate_defects_and_risk(defects, {"acceptances": []})
    assert result["release_ok"] is True


def test_plan_mode_does_not_execute_and_includes_all_stems(mod, tmp_path: Path):
    result = mod.run_catalogue(execute=False)
    assert result["mode"] == "plan"
    assert result["excluded_suites"] == ["performance"]
    assert "performance" not in result["manifests_found"]
    # All planned commands are status planned
    for suite in result["suite_results"]:
        for cmd in suite.get("commands") or []:
            assert cmd["status"] == "planned"
    assert len(result["plan"]) >= 12


def test_cli_plan_writes_report(mod, tmp_path: Path):
    out = tmp_path / "catalogue.json"
    code = mod.main(["--plan", "--out", str(out)])
    # With zero defects in repo register, plan should succeed (exit 0)
    assert out.is_file()
    data = json.loads(out.read_text(encoding="utf-8"))
    assert data["ticket"] == "2190"
    assert data["mode"] == "plan"
    assert code in (0, 2)
    if data["release_ok"]:
        assert code == 0
    else:
        assert code == 2
