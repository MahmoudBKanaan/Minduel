"""Unit tests for E2E invariant monitor (ticket 2223)."""

from __future__ import annotations

import importlib.util
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
E2E = ROOT / "tests" / "e2e"
CLI = Path(__file__).resolve().parent / "e2e_invariant_monitor.py"


def _load_monitor():
    sys.path.insert(0, str(E2E))
    from common import invariant_monitor as mod

    return mod


def _load_cli():
    spec = importlib.util.spec_from_file_location("e2e_invariant_monitor", CLI)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def mon():
    return _load_monitor()


def test_clean_stream_passes(mon):
    result = mon.evaluate_invariants(
        client_a_events=[
            {"kind": "BOTH_SCORES_LOCKED", "round": 1},
            {"kind": "SCORE_REVEALED", "round": 1},
            {"kind": "ROUND_STARTED", "round": 1, "battle_id": "b1", "sequence": 1},
        ],
        client_b_events=[
            {"kind": "BOTH_SCORES_LOCKED", "round": 1},
            {"kind": "SCORE_REVEALED", "round": 1},
            {"kind": "ROUND_STARTED", "round": 1, "battle_id": "b1", "sequence": 1},
        ],
        server_events=[
            {"kind": "BATTLE_RESULT", "battle_id": "b1"},
            {"kind": "EXPERIENCE_AWARDED", "account_id": "winner", "battle_id": "b1"},
        ],
    )
    assert result.ok is True
    assert result.violations == []


def test_early_score_reveal_fails(mon):
    result = mon.evaluate_invariants(
        client_a_events=[{"kind": "SCORE_REVEALED", "round": 3}],
        client_b_events=[],
        server_events=[],
    )
    assert result.ok is False
    assert any(v.code == "EARLY_SCORE_REVEAL" for v in result.violations)


def test_live_strike_field_fails(mon):
    result = mon.evaluate_invariants(
        client_a_events=[{"phase": "live", "strike_total": 2}],
        client_b_events=[],
        server_events=[],
    )
    assert result.ok is False
    assert any(v.code == "LIVE_STRIKE_FIELD" for v in result.violations)


def test_duplicate_round_fails(mon):
    result = mon.evaluate_invariants(
        client_a_events=[
            {"kind": "ROUND_STARTED", "round": 5},
            {"kind": "ROUND_STARTED", "round": 5},
        ],
        client_b_events=[],
        server_events=[],
    )
    assert any(v.code == "DUPLICATE_ROUND" for v in result.violations)


def test_duplicate_result_and_experience_fail(mon):
    result = mon.evaluate_invariants(
        client_a_events=[],
        client_b_events=[],
        server_events=[
            {"kind": "BATTLE_RESULT", "battle_id": "b9"},
            {"kind": "BATTLE_RESULT", "battle_id": "b9"},
            {"kind": "EXPERIENCE_AWARDED", "account_id": "u1", "battle_id": "b9"},
            {"kind": "EXPERIENCE_AWARDED", "account_id": "u1", "battle_id": "b9"},
        ],
    )
    codes = {v.code for v in result.violations}
    assert "DUPLICATE_RESULT" in codes
    assert "DUPLICATE_EXPERIENCE" in codes


def test_divergent_sequence_fails(mon):
    result = mon.evaluate_invariants(
        client_a_events=[
            {"kind": "STATE", "round": 1, "battle_id": "b1", "sequence": 10},
        ],
        client_b_events=[
            {"kind": "STATE", "round": 1, "battle_id": "b1", "sequence": 11},
        ],
        server_events=[],
    )
    assert any(v.code == "DIVERGENT_SEQUENCE" for v in result.violations)


def test_cli_self_check():
    cli = _load_cli()
    assert cli.main(["--self-check"]) == 0
