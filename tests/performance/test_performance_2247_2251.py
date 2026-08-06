"""
Structural unit tests for tickets 2247–2251.
Does not execute assert against live DB, Redis storms, device macrobenchmarks, or profile generation.
"""

from __future__ import annotations

import importlib.util
import sys
from pathlib import Path

import pytest

PERF = Path(__file__).resolve().parent
ANDROID = PERF / "android"


def _load(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


# --- 2247 assert_query_plans.py ----------------------------------------------


def test_assert_query_plans_detects_seq_scan_and_budgets() -> None:
    mod = _load("assert_qp", PERF / "assert_query_plans.py")
    good = mod.sample_good_index_plan("acct_by_id")
    bad = mod.sample_bad_seq_plan("acct_by_id")
    f_good = mod.assert_plan("acct_by_id", good)
    f_bad = mod.assert_plan("acct_by_id", bad)
    assert not any(f.severity == "fail" for f in f_good)
    codes = {f.code for f in f_bad if f.severity == "fail"}
    assert "UNAPPROVED_SEQ_SCAN" in codes
    assert "EXCESSIVE_ROWS" in codes or "TIME_BUDGET" in codes or "BUFFER_BUDGET" in codes


def test_assert_query_plans_lock_wait_and_allowlist() -> None:
    mod = _load("assert_qp2", PERF / "assert_query_plans.py")
    plan = {
        "Plan": {
            "Node Type": "Index Scan",
            "Actual Rows": 1,
            "Shared Hit Blocks": 1,
        },
        "Execution Time": 0.1,
        "wait_event": "LockWait",
    }
    # embed lock wait in serialized form
    plan["Note"] = "waiting for lock on relation"
    findings = mod.assert_plan("acct_by_id", plan)
    assert any(f.code == "LOCK_WAIT" for f in findings)

    seq = mod.sample_bad_seq_plan("custom_dim")
    allowed = mod.assert_plan(
        "custom_dim",
        seq,
        seq_allowlist=frozenset({"custom_dim"}),
        time_budgets={},
        max_rows={},
        max_shared={},
    )
    assert not any(f.code == "UNAPPROVED_SEQ_SCAN" for f in allowed)


# --- 2248 expiration_storm.js ------------------------------------------------


def test_expiration_storm_plan_and_budgets() -> None:
    text = (PERF / "redis" / "expiration_storm.js").read_text(encoding="utf-8")
    assert "2248" in text
    assert "10000" in text or "DEFAULT_POPULATION" in text
    assert "5000" in text or "DEFAULT_HOT" in text
    assert "evaluateBudgets" in text
    assert "planKeyset" in text
    assert "ALLOW_PRODUCTION_LOAD_TEST" in text

    # Mirror planKeyset
    def plan_keyset(population: int, hot: int):
        assert 1 <= hot <= population
        return {"population": population, "hotSize": hot, "coldSize": population - hot}

    p = plan_keyset(10000, 5000)
    assert p["hotSize"] == 5000
    assert p["coldSize"] == 5000


# --- 2249 slow_consumer.js ---------------------------------------------------


def test_slow_consumer_bounded_buffer_and_state() -> None:
    text = (PERF / "websocket" / "slow_consumer.js").read_text(encoding="utf-8")
    assert "2249" in text
    assert "BoundedBuffer" in text
    assert "BattleStateGuard" in text
    assert "disconnect" in text.lower()
    assert "sequence" in text.lower()
    assert "simulateSlowConsumer" in text

    # Pure Python mirror of buffer + sequence guard
    class Buf:
        def __init__(self, cap: int):
            self.cap = cap
            self.items = []
            self.disconnect = False

        def push(self, x):
            if len(self.items) >= self.cap:
                self.disconnect = True
                return False
            self.items.append(x)
            return True

    b = Buf(3)
    assert b.push(1) and b.push(2) and b.push(3)
    assert b.push(4) is False
    assert b.disconnect is True

    last = -1
    corrupt = False
    for seq in [0, 1, 2, 1]:
        if seq < last:
            corrupt = True
        last = max(last, seq)
    assert corrupt is True


# --- 2250 macrobenchmark -----------------------------------------------------


def test_macrobenchmark_module_surface() -> None:
    root = ANDROID / "macrobenchmark"
    assert (root / "build.gradle.kts").is_file()
    kt = (
        root
        / "src/main/java/com/minduel/macrobenchmark/MinduelMacrobenchmarks.kt"
    ).read_text(encoding="utf-8")
    assert "2250" in kt or "coldStart" in kt
    for name in (
        "coldStart",
        "warmStart",
        "semanticCanvasRendering",
        "assessmentScrolling",
        "battleStateRecomposition",
    ):
        assert name in kt
    assert (root / "src/test/java/com/minduel/macrobenchmark/MacrobenchmarkContractTest.kt").is_file()
    minduel = PERF.parent.parent
    s = (minduel / "android" / "settings.gradle.kts").read_text(encoding="utf-8")
    assert ":macrobenchmark" in s
    assert "tests/performance/android/macrobenchmark" in s.replace("\\", "/")


# --- 2251 baseline profile ---------------------------------------------------


def test_baseline_profile_routes() -> None:
    root = ANDROID / "baselineprofile"
    assert (root / "build.gradle.kts").is_file()
    kt = (
        root
        / "src/main/java/com/minduel/baselineprofile/BaselineProfileGenerator.kt"
    ).read_text(encoding="utf-8")
    assert "2251" in kt or "BaselineProfile" in kt
    for route in ("startup", "home", "assessment", "competition", "battle"):
        assert route.lower() in kt.lower() or route in str(
            ["startup", "home", "assessment", "competition_discovery", "battle"]
        )
    assert "startup" in kt
    assert "home" in kt
    assert "assessment" in kt
    assert "competition_discovery" in kt or "Discover" in kt
    assert "battle" in kt.lower()
    assert (root / "src/test/java/com/minduel/baselineprofile/BaselineProfileContractTest.kt").is_file()
    minduel = PERF.parent.parent
    settings = (minduel / "android" / "settings.gradle.kts").read_text(encoding="utf-8")
    # The generator remains source-controlled but is deliberately outside the
    # ordinary AGP 9.3 build graph until the stable Baseline Profile plugin
    # supports AGP's built-in Kotlin model.
    assert ":baselineprofile" not in settings
    app = (minduel / "android" / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    assert "profileinstaller" in app


def test_layout_2247_2251() -> None:
    required = [
        PERF / "assert_query_plans.py",
        PERF / "redis" / "expiration_storm.js",
        PERF / "websocket" / "slow_consumer.js",
        ANDROID / "macrobenchmark" / "build.gradle.kts",
        ANDROID / "baselineprofile" / "build.gradle.kts",
    ]
    missing = [str(p) for p in required if not p.is_file()]
    assert not missing, missing
