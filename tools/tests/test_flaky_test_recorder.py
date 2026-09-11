"""Unit tests for flaky test recorder release gate (ticket 2175)."""

from __future__ import annotations

import importlib.util
import json
from pathlib import Path

import pytest

MOD_PATH = Path(__file__).resolve().parent / "flaky_test_recorder.py"


def _load():
    import sys

    name = "flaky_test_recorder"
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


def test_pass_after_retry_is_recorded_as_flaky(mod):
    rec = mod.TestRunRecord(
        test_id="TST-UNIT-A",
        suite_id="SUITE-UNIT",
        outcome="pass",
        retries=1,
    )
    assert rec.outcome == "flaky"


def test_invalid_outcome_rejected(mod):
    with pytest.raises(ValueError):
        mod.TestRunRecord(test_id="x", suite_id="s", outcome="maybe")


def test_flake_rate_zero_when_all_pass(mod):
    history = [
        {
            "suite_id": "SUITE-UNIT",
            "records": [
                {"test_id": "a", "outcome": "pass", "required_suite": True},
                {"test_id": "b", "outcome": "pass", "required_suite": True},
            ],
        }
    ]
    assert mod.compute_required_suite_flake_rate(history) == 0.0


def test_flake_rate_reaches_half_percent_threshold(mod):
    # 1 flaky in 200 required outcomes => 0.5%
    records = [{"test_id": f"t{i}", "outcome": "pass", "required_suite": True} for i in range(199)]
    records.append({"test_id": "flaky", "outcome": "flaky", "required_suite": True})
    history = [{"suite_id": "SUITE-UNIT", "records": records}]
    rate = mod.compute_required_suite_flake_rate(history)
    assert rate == pytest.approx(0.005)
    result = mod.evaluate_release_gate(history=history, quarantine_entries=[], max_flake_rate=0.005)
    assert result["release_ok"] is False
    assert any("flake rate" in e for e in result["errors"])


def test_flake_rate_below_threshold_passes(mod):
    records = [{"test_id": f"t{i}", "outcome": "pass", "required_suite": True} for i in range(201)]
    records.append({"test_id": "flaky", "outcome": "flaky", "required_suite": True})
    history = [{"suite_id": "SUITE-UNIT", "records": records}]
    rate = mod.compute_required_suite_flake_rate(history)
    assert rate < 0.005
    result = mod.evaluate_release_gate(history=history, quarantine_entries=[], max_flake_rate=0.005)
    assert result["release_ok"] is True


def test_critical_quarantine_fails_release(mod):
    result = mod.evaluate_release_gate(
        history=[],
        quarantine_entries=[{"test_id": "TST-CRIT-1", "critical": True}],
        max_flake_rate=0.005,
    )
    assert result["release_ok"] is False
    assert "TST-CRIT-1" in result["critical_quarantined"]


def test_non_critical_quarantine_alone_does_not_fail(mod):
    result = mod.evaluate_release_gate(
        history=[],
        quarantine_entries=[{"test_id": "TST-OPT", "critical": False}],
        max_flake_rate=0.005,
    )
    assert result["release_ok"] is True


def test_append_and_load_history(mod, tmp_path: Path):
    history = tmp_path / "flake-history.jsonl"
    run = mod.SuiteRun(
        suite_id="SUITE-UNIT",
        build_id="b1",
        environment="ci",
        timestamp_utc="2026-07-26T00:00:00Z",
        records=[
            mod.TestRunRecord(
                test_id="TST-A",
                suite_id="SUITE-UNIT",
                outcome="pass",
                critical=True,
            )
        ],
    )
    mod.append_suite_run(history, run)
    loaded = mod.load_history(history)
    assert len(loaded) == 1
    assert loaded[0]["build_id"] == "b1"
    assert loaded[0]["records"][0]["test_id"] == "TST-A"


def test_cli_evaluate_exit_codes(mod, tmp_path: Path):
    hist = tmp_path / "h.jsonl"
    quar = tmp_path / "q.yaml"
    quar.write_text("entries: []\n", encoding="utf-8")
    hist.write_text("", encoding="utf-8")
    assert mod.main(["evaluate", "--history", str(hist), "--quarantine", str(quar)]) == 0

    quar.write_text(
        "entries:\n  - test_id: TST-C\n    critical: true\n",
        encoding="utf-8",
    )
    assert mod.main(["evaluate", "--history", str(hist), "--quarantine", str(quar)]) == 2


def test_cli_record(mod, tmp_path: Path):
    hist = tmp_path / "h.jsonl"
    inp = tmp_path / "run.json"
    inp.write_text(
        json.dumps(
            {
                "suite_id": "SUITE-STATIC",
                "build_id": "b",
                "environment": "ci",
                "records": [{"test_id": "t1", "outcome": "pass"}],
            }
        ),
        encoding="utf-8",
    )
    assert mod.main(["record", "--input", str(inp), "--history", str(hist)]) == 0
    assert hist.is_file()
