"""
Structural unit tests for tickets 2238–2241.

Does not execute bulk generation, k6, go load, or network I/O against staging.
"""

from __future__ import annotations

import importlib.util
import sys
from pathlib import Path

import pytest

PERF = Path(__file__).resolve().parent
DATA = PERF / "data"
WS = PERF / "ws"


def _load_module(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


# --- 2238 generate_catalogue.py ----------------------------------------------


def test_generate_catalogue_module_envelope() -> None:
    mod = _load_module("gen_catalogue", DATA / "generate_catalogue.py")
    assert mod.DEFAULT_COMPETITIONS == 1000
    assert mod.count_localisation_rows(50_000, ("en", "ar")) == 100_000
    mod.validate_envelope(1000, 100_000)
    with pytest.raises(ValueError):
        mod.validate_envelope(999, 100_000)
    with pytest.raises(ValueError):
        mod.validate_envelope(1000, 99_999)


def test_generate_catalogue_synthetic_not_production_copy() -> None:
    mod = _load_module("gen_catalogue2", DATA / "generate_catalogue.py")
    comps = list(mod.generate_competitions(3, "unit-seed"))
    assert len(comps) == 6  # 3 comps × 2 langs
    assert all("[PERF]" in c.title or "[أداء]" in c.title for c in comps)
    assert all(c.lifecycle == "APPROVED" for c in comps)
    qs = list(mod.generate_questions(5, 3, "unit-seed"))
    assert len(qs) == 10
    assert all(
        q.prompt.startswith("Synthetic") or q.prompt.startswith("سؤال اصطناعي")
        for q in qs
    )
    # Deterministic ids
    a = list(mod.generate_competitions(1, "unit-seed"))
    b = list(mod.generate_competitions(1, "unit-seed"))
    assert a[0].competition_id == b[0].competition_id


def test_generate_catalogue_sql_escape() -> None:
    mod = _load_module("gen_catalogue3", DATA / "generate_catalogue.py")
    assert mod.sql_quote("a'b") == "'a''b'"


# --- 2239 generate_vectors.py ------------------------------------------------


def test_generate_vectors_deterministic_and_bounded() -> None:
    mod = _load_module("gen_vectors", DATA / "generate_vectors.py")
    v1 = mod.generate_vector("seed-a")
    v2 = mod.generate_vector("seed-a")
    v3 = mod.generate_vector("seed-b")
    assert v1.values == v2.values
    assert v1.confidence == v2.confidence
    assert v1.vector_id == v2.vector_id
    assert v1.values != v3.values
    assert len(v1.values) == 32
    assert len(v1.confidence) == 32
    assert all(-1.0 <= x <= 1.0 for x in v1.values)
    assert all(0.0 <= c <= 1.0 for c in v1.confidence)


def test_generate_vectors_range_and_similarity() -> None:
    mod = _load_module("gen_vectors2", DATA / "generate_vectors.py")
    vecs = list(mod.generate_vector_range(1, 10))
    assert len(vecs) == 10
    sim = mod.cosine_similarity(vecs[0].values, vecs[0].values)
    assert abs(sim - 1.0) < 1e-9
    w = mod.confidence_weighted_similarity(vecs[0], vecs[1])
    assert 0.0 <= w <= 1.0
    sql = mod.vectors_to_sql(vecs[:2])
    assert "generated_vector" in sql
    assert "cardinality(values) = 32" in sql


# --- 2240 generate_history.sql -----------------------------------------------


def test_generate_history_sql_constraints_and_entities() -> None:
    text = (DATA / "generate_history.sql").read_text(encoding="utf-8")
    assert "2240" in text
    assert "minduel.perf_allow_bulk_seed" in text
    assert "battle" in text.lower()
    assert "peer_score" in text
    assert "battle_result" in text
    assert "block_edge" in text
    assert "report" in text
    assert "score BETWEEN 0 AND 10" in text or "score BETWEEN 0 AND 10" in text.replace(
        "\n", " "
    )
    assert "GREATEST(0, account_a_raw - account_a_penalty)" in text
    assert "ck_result_winner" in text or "winner_account_id" in text
    assert "ck_block_distinct" in text or "blocker_account_id <> blocked_account_id" in text
    assert "ck_report_distinct" in text or "reporter_account_id <> target_account_id" in text
    assert "v_seed_history_cardinalities" in text
    assert "v_seed_result_constraint_check" in text
    assert "SYNTHETIC_" in text


# --- 2241 connection_driver.go -----------------------------------------------


def test_ws_driver_source_capabilities() -> None:
    text = (WS / "connection_driver.go").read_text(encoding="utf-8")
    assert "2241" in text
    assert "20000" in text
    assert "ACK" in text
    assert "HEARTBEAT" in text
    assert "slow" in text.lower()
    assert "reconnect" in text.lower() or "Reconnect" in text
    assert "afterSequence" in text or "Replay" in text or "replay" in text
    assert "ALLOW_PRODUCTION_LOAD_TEST" in text
    assert "gorilla/websocket" in (WS / "go.mod").read_text(encoding="utf-8")
    assert (WS / "connection_driver_test.go").is_file()


def test_package_layout_2238_2241() -> None:
    required = [
        DATA / "generate_catalogue.py",
        DATA / "generate_vectors.py",
        DATA / "generate_history.sql",
        WS / "connection_driver.go",
        WS / "connection_driver_test.go",
        WS / "go.mod",
    ]
    missing = [str(p) for p in required if not p.is_file()]
    assert not missing, missing
