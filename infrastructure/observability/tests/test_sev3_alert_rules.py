"""Structural tests for SEV-3 alert rule YAML (tickets 2124, 2126, 2128)."""

from __future__ import annotations

import pytest

from alert_support import assert_common_sev3_shape, load_alert

ERROR_RATE = "sev3-error-rate.yaml"
QUEUE = "sev3-queue-starvation.yaml"
COST = "sev3-cost-anomaly.yaml"


@pytest.mark.parametrize("filename", [ERROR_RATE, QUEUE, COST])
def test_sev3_alert_common_shape(filename: str) -> None:
    alert = load_alert(filename)
    assert_common_sev3_shape(alert)


def test_error_rate_tickets_application_oncall() -> None:
    alert = load_alert(ERROR_RATE)
    assert alert["alert_id"] == "SEV3-ERROR-RATE"
    assert alert["alertname"] == "Sev3ErrorRate"
    assert "application_oncall" in alert["response"]["roles"]
    assert alert["labels"]["ticket"] == "true"
    assert alert["labels"]["notify"] == "true"
    assert "error-rate" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "http_server_requests" in expr
    assert "environment" in expr and "release" in expr
    assert alert["routing"]["receiver"] == "minduel-sev3-application-ticket"


def test_queue_starvation_notifies_product_and_sre() -> None:
    alert = load_alert(QUEUE)
    assert alert["alert_id"] == "SEV3-QUEUE-STARVATION"
    assert alert["alertname"] == "Sev3QueueStarvation"
    roles = set(alert["response"]["roles"])
    assert "product" in roles
    assert "sre" in roles
    assert alert["labels"]["notify_product"] == "true"
    assert alert["labels"]["notify_sre"] == "true"
    assert "queue-starvation" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "queue_membership_total" in expr
    assert "5m_plus" in expr
    assert alert["routing"]["receiver"] == "minduel-sev3-product-sre-ticket"


def test_cost_anomaly_notifies_sre_and_finance() -> None:
    alert = load_alert(COST)
    assert alert["alert_id"] == "SEV3-COST-ANOMALY"
    assert alert["alertname"] == "Sev3CostAnomaly"
    roles = set(alert["response"]["roles"])
    assert "sre" in roles
    assert "finance" in roles
    assert alert["labels"]["notify_sre"] == "true"
    assert alert["labels"]["notify_finance"] == "true"
    assert "cost-anomaly" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "runtime_cost_total" in expr or "minduel_cost_anomaly_total" in expr
    assert "TURN" in expr or "turn" in expr.lower() or "EGRESS" in expr
    assert alert["routing"]["receiver"] == "minduel-sev3-sre-finance-ticket"


@pytest.mark.parametrize("filename", [ERROR_RATE, QUEUE, COST])
def test_sev3_inject_signals_present(filename: str) -> None:
    alert = load_alert(filename)
    signals = alert["condition"].get("inject_signals") or []
    assert signals
    types = {s.get("type") for s in signals}
    assert "metric" in types
    assert "log" in types
