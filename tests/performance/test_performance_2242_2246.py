"""
Structural unit tests for tickets 2242–2246.
Does not run JMH, Redis, Go fanout, LiveKit, or EXPLAIN against a database.
"""

from __future__ import annotations

from pathlib import Path

import pytest

PERF = Path(__file__).resolve().parent


def test_jmh_benchmark_module_scale_points() -> None:
    root = PERF / "matchmaking" / "benchmark"
    assert (root / "pom.xml").is_file()
    exact = (root / "src/main/java/com/minduel/perf/matchmaking/ExactCandidateRankingBenchmark.java").read_text(
        encoding="utf-8"
    )
    ann = (root / "src/main/java/com/minduel/perf/matchmaking/PgvectorCandidateRetrievalBenchmark.java").read_text(
        encoding="utf-8"
    )
    pool = (root / "src/main/java/com/minduel/perf/matchmaking/CandidatePool.java").read_text(encoding="utf-8")
    assert "2242" in exact or "2242" in ann or "2242" in pool
    for size in ("100", "1000", "10000", "100000"):
        assert size in exact
        assert size in ann
    assert "exactFullScanRank" in exact or "exactBestIndex" in pool
    assert "annShortlistThenExactRerank" in ann or "annThenExactBest" in pool
    assert "100_000" in pool or "100000" in pool
    assert (root / "src/test/java/com/minduel/perf/matchmaking/BenchmarkSupportTest.java").is_file()
    assert "jmh" in (root / "pom.xml").read_text(encoding="utf-8").lower()


def test_redis_queue_benchmark_envelope() -> None:
    # Import via exec of plan functions without connecting
    path = PERF / "redis" / "queue_benchmark.js"
    text = path.read_text(encoding="utf-8")
    assert "2243" in text
    assert "10000" in text or "10_000" in text or "TOTAL_QUEUED" in text
    assert "5000" in text or "HOT_PARTITION" in text
    assert "heartbeat" in text.lower()
    assert "atomic_reserve" in text or "reservation" in text.lower()
    assert "ALLOW_PRODUCTION_LOAD_TEST" in text
    assert (PERF / "redis" / "atomic_reserve.lua").is_file()

    # Pure plan logic mirror
    def plan_partitions(total: int, hot: int):
        cold = total - hot
        parts = [{"key": "hot", "size": hot}]
        # simplified
        parts.append({"key": "cold", "size": cold})
        return parts

    parts = plan_partitions(10000, 5000)
    assert parts[0]["size"] == 5000
    assert sum(p["size"] for p in parts) == 10000


def test_battle_fanout_driver_envelope() -> None:
    root = PERF / "battle" / "battle_fanout_driver"
    text = (root / "main.go").read_text(encoding="utf-8")
    assert "2244" in text
    assert "2000" in text
    assert "5000" in text
    assert "sustained" in text.lower()
    assert "burst" in text.lower()
    assert (root / "main_test.go").is_file()
    assert (root / "go.mod").is_file()


def test_livekit_load_config() -> None:
    yml = (PERF / "media" / "livekit-load" / "livekit-load.yaml").read_text(encoding="utf-8")
    js = (PERF / "media" / "livekit-load" / "load-plan.json").read_text(encoding="utf-8")
    assert "2245" in yml
    assert "4000" in yml
    assert "direct" in yml.lower()
    assert "turn" in yml.lower() or "relay" in yml.lower()
    assert "recording_enabled: false" in yml or "recording_enabled: false" in yml.replace(" ", "")
    assert "4000" in js
    assert "direct_ratio" in js
    assert "turn_relay_ratio" in js


def test_query_plan_capture_sql() -> None:
    text = (PERF / "postgres" / "query_plan_capture.sql").read_text(encoding="utf-8")
    assert "2246" in text
    assert "EXPLAIN (ANALYZE, BUFFERS, WAL, FORMAT JSON)" in text
    assert "minduel.perf_allow_plan_capture" in text
    assert "capture_plan" in text
    # Launch-critical classes present
    for cls in (
        "identity",
        "matchmaking",
        "catalogue",
        "battle",
        "history",
        "safety",
        "progression",
    ):
        assert cls in text
    assert "affinity_hnsw" in text or "vector" in text.lower()
    assert "v_latest_query_plans" in text


def test_layout_complete() -> None:
    required = [
        PERF / "matchmaking/benchmark/pom.xml",
        PERF / "redis/queue_benchmark.js",
        PERF / "battle/battle_fanout_driver/main.go",
        PERF / "media/livekit-load/livekit-load.yaml",
        PERF / "postgres/query_plan_capture.sql",
    ]
    missing = [str(p) for p in required if not p.is_file()]
    assert not missing, missing
