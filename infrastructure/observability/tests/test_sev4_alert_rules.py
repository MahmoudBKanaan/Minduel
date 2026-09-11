"""Structural tests for SEV-4 content quality alert (ticket 2130)."""

from __future__ import annotations

from alert_support import assert_common_sev4_shape, load_alert

CONTENT = "sev4-content-quality.yaml"


def test_sev4_content_quality_shape_and_queue() -> None:
    alert = load_alert(CONTENT)
    assert_common_sev4_shape(alert)
    assert alert["alert_id"] == "SEV4-CONTENT-QUALITY"
    assert alert["alertname"] == "Sev4ContentQuality"
    assert alert["response"]["queue"] == "content_operations"
    assert alert["response"]["planned_remediation"] is True
    assert "content_operations" in alert["response"]["roles"]
    assert "content-quality" in alert["annotations"]["runbook_url"]
    assert alert["routing"]["receiver"] == "minduel-sev4-content-operations-queue"
    expr = alert["condition"]["expr"]
    assert "environment" in expr and "release" in expr
    assert "minduel_question_abandonment_total" in expr or "minduel_content_quality_anomaly_total" in expr
    signals = alert["condition"]["inject_signals"]
    assert {s["type"] for s in signals} >= {"metric", "log"}
