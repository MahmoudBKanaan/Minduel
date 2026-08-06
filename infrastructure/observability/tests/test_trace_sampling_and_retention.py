"""Tests for trace sampling policy and telemetry retention (tickets 2132–2133)."""

from __future__ import annotations

from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[1]
SAMPLING = ROOT / "config" / "trace-sampling.yaml"
RETENTION = ROOT / "config" / "telemetry-retention.yaml"
OTEL = ROOT.parents[0] / "otel" / "otel-collector.yaml"


def test_trace_sampling_elevates_errors_and_battle_conflicts_never_bodies() -> None:
    data = yaml.safe_load(SAMPLING.read_text(encoding="utf-8"))
    assert data["control_id"] == "MINDUEL-TRACE-SAMPLING"
    policy = data["policy"]
    assert policy["default_head_sample_ratio"] <= 0.1
    never = set(policy["never_record"])
    for key in (
        "request.body",
        "response.body",
        "http.request.body",
        "authorization",
        "affinity_vector",
        "report_note",
        "access_token",
    ):
        assert key in never or any(key in n for n in never)
    names = {r["name"] for r in policy["elevated_rules"]}
    assert "errors" in names
    assert "battle_state_conflicts" in names
    for rule in policy["elevated_rules"]:
        if rule["name"] in {"errors", "battle_state_conflicts"}:
            assert rule["sample_ratio"] == 1.0
    tail = policy["otel_collector"]["processors"]["tail_sampling"]["policies"]
    tail_names = {p["name"] for p in tail}
    assert "errors-always" in tail_names
    assert "battle-state-conflict" in tail_names
    assert "probabilistic-baseline" in tail_names


def test_otel_collector_wires_sampling_and_body_drop() -> None:
    text = OTEL.read_text(encoding="utf-8")
    assert "probabilistic_sampler" in text
    assert "tail_sampling" in text
    assert "minduel.battle.state_conflict" in text
    assert "http.request.body" in text
    assert "attributes/drop_restricted" in text
    assert "transform/redact" in text
    # Traces pipeline order includes drop before sample
    assert "attributes/drop_restricted" in text
    assert text.index("attributes/drop_restricted") < text.index("tail_sampling")


def test_telemetry_retention_30_hot_90_archive_audit_separate() -> None:
    data = yaml.safe_load(RETENTION.read_text(encoding="utf-8"))
    assert data["control_id"] == "MINDUEL-TELEMETRY-RETENTION"
    ops = data["streams"]["operational_logs"]
    assert ops["hot"]["days"] == 30
    assert ops["archive"]["max_days"] == 90
    assert ops["total_max_days"] == 90
    audit = data["streams"]["security_audit_evidence"]
    assert audit["separate_store"] is True
    assert audit["must_not_use_operational_log_bucket"] is True
    assert data["constraints"]["operational_logs_hot_days"] == 30
    assert data["constraints"]["operational_logs_archive_max_days"] == 90
    assert data["constraints"]["security_audit_separate"] is True
    assert data["constraints"]["no_indefinite_retention"] is True
