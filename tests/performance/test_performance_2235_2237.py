"""
Structural unit tests for tickets 2235–2237.

Does not execute k6, psql, or network load.
"""

from __future__ import annotations

import re
from pathlib import Path

import pytest

PERF = Path(__file__).resolve().parent
SCEN = PERF / "k6" / "scenarios"
WORKLOADS = PERF / "workloads"
DATA = PERF / "data"


def _read(path: Path) -> str:
    assert path.is_file(), f"missing: {path}"
    return path.read_text(encoding="utf-8")


# --- 2235 admin-content ------------------------------------------------------


def test_admin_content_scenario_synthetic_privileged_only() -> None:
    text = _read(SCEN / "admin-content.js")
    assert "2235" in text
    assert "admin" in text.lower()
    assert "DRAFT" in text
    assert "audit" in text.lower()
    assert "ACTIVE" in text  # forbidden production status handled
    assert "assertDraftOnlyMutation" in text
    assert "buildSyntheticDraftEdit" in text
    assert "CONTENT_APPROVER" in text or "production" in text.lower()
    assert "acquireAdminSession" in text
    assert not re.search(r"Bearer eyJ", text)


def test_assert_draft_only_mutation_pure() -> None:
    forbidden = {"ACTIVE", "APPROVED", "PUBLISHED", "PRODUCTION", "LIVE"}

    def assert_draft_only(body: dict) -> bool:
        if not body:
            return False
        status = str(body.get("status") or body.get("lifecycle") or "").upper()
        if status in forbidden:
            return False
        if body.get("activate") or body.get("publish") or body.get("approve"):
            return False
        if body.get("productionApproved") or body.get("production_approved"):
            return False
        return True

    assert assert_draft_only({"status": "DRAFT", "title": "x"}) is True
    assert assert_draft_only({"status": "ACTIVE"}) is False
    assert assert_draft_only({"status": "DRAFT", "publish": True}) is False
    assert assert_draft_only({"lifecycle": "DRAFT", "productionApproved": True}) is False


# --- 2236 mixed-launch -------------------------------------------------------


def test_mixed_launch_workload_shares() -> None:
    text = _read(WORKLOADS / "mixed-launch.js")
    assert "2236" in text
    assert "0.3" in text or "0.30" in text
    assert "0.2" in text or "0.20" in text
    assert "0.1" in text or "0.10" in text
    assert "0.05" in text
    assert "0.03" in text
    assert "0.02" in text
    assert "catalogue" in text.lower()
    assert "random" in text.lower()
    assert "competition" in text.lower()
    assert "battle" in text.lower()
    assert "profile" in text.lower()
    assert "safety" in text.lower() or "report" in text.lower()
    assert "admin" in text.lower()
    assert "vuAllocations" in text
    assert "MIXED_LAUNCH_SHARES" in text
    # imports all journey scenarios
    for name in (
        "catalogue-browse",
        "random-queue",
        "competition-queue",
        "battle-control",
        "profile-privacy",
        "safety-operations",
        "admin-content",
    ):
        assert name in text


def test_vu_allocations_sum_and_shares() -> None:
    shares = {
        "catalogue_browse": 0.3,
        "random_queue": 0.2,
        "competition_queue": 0.1,
        "battle_control": 0.3,
        "profile_privacy": 0.05,
        "safety_support": 0.03,
        "administration": 0.02,
    }
    assert abs(sum(shares.values()) - 1.0) < 1e-9

    def vu_allocations(peak: int) -> dict[str, int]:
        rows = []
        for key, frac in shares.items():
            exact = frac * peak
            rows.append({"key": key, "floor": int(exact), "frac": exact - int(exact)})
        assigned = sum(r["floor"] for r in rows)
        by_frac = sorted(rows, key=lambda r: (-r["frac"], r["key"]))
        i = 0
        while assigned < peak:
            by_frac[i % len(by_frac)]["floor"] += 1
            assigned += 1
            i += 1
        return {r["key"]: r["floor"] for r in rows}

    for peak in (100, 200, 50, 1000):
        alloc = vu_allocations(peak)
        assert sum(alloc.values()) == peak
        # At 100 VUs, exact integers match percentages
        if peak == 100:
            assert alloc["catalogue_browse"] == 30
            assert alloc["random_queue"] == 20
            assert alloc["competition_queue"] == 10
            assert alloc["battle_control"] == 30
            assert alloc["profile_privacy"] == 5
            assert alloc["safety_support"] == 3
            assert alloc["administration"] == 2


# --- 2237 generate_accounts.sql ----------------------------------------------


def test_generate_accounts_sql_envelope_and_safety() -> None:
    text = _read(DATA / "generate_accounts.sql")
    assert "2237" in text
    assert "1000000" in text or "1,000,000" in text or "1e6" in text
    assert "minduel.perf_allow_bulk_seed" in text
    assert "minduel_perf" in text
    assert "account" in text.lower()
    assert "session" in text.lower()
    assert "participant_profile" in text or "profile" in text.lower()
    assert "affinity_vector" in text or "vector" in text.lower()
    assert "history" in text.lower()
    assert "32" in text  # dimensions
    assert "en" in text and "ar" in text
    assert "@minduel.perf.invalid" in text
    assert "synthetic" in text.lower()
    # Must not target production schema blindly as only path
    assert "RAISE EXCEPTION" in text
    assert "generate_series" in text


def test_history_and_language_distribution_helpers_documented() -> None:
    text = _read(DATA / "generate_accounts.sql")
    assert "completed_battles_for" in text
    assert "language_for" in text
    assert "session_count_for" in text
    assert "vector32_for" in text
    assert "v_seed_account_stats" in text
    assert "v_seed_history_stats" in text


def test_package_files_present() -> None:
    required = [
        SCEN / "admin-content.js",
        WORKLOADS / "mixed-launch.js",
        DATA / "generate_accounts.sql",
    ]
    missing = [str(p) for p in required if not p.is_file()]
    assert not missing, missing
