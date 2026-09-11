"""Ticket 2129: synthetic alert test for SEV3 cost anomaly.

Inject metric/log condition; verify route, deduplication, acknowledgement and recovery notification.
"""

from __future__ import annotations

from alert_support import SyntheticAlertRouter, load_alert

COST = "sev3-cost-anomaly.yaml"


def _metric(alert: dict, environment: str, release: str) -> dict:
    metric_signals = [s for s in alert["condition"]["inject_signals"] if s.get("type") == "metric"]
    assert metric_signals
    return {
        "type": "metric",
        "name": metric_signals[0]["name"],
        "environment": environment,
        "release": release,
        "value": 1,
    }


def _log(alert: dict, environment: str, release: str) -> dict:
    log_signals = [s for s in alert["condition"]["inject_signals"] if s.get("type") == "log"]
    assert log_signals
    return {
        "type": "log",
        "match": log_signals[0]["match"],
        "environment": environment,
        "release": release,
    }


def test_synthetic_sev3_cost_anomaly_full_lifecycle() -> None:
    router = SyntheticAlertRouter()
    alert = load_alert(COST)
    env, rel = "staging", "2026.07.26-cost.full.1"

    page1 = router.inject_and_route(
        alert, environment=env, release=rel, signal=_metric(alert, env, rel)
    )
    assert page1.kind == "page"
    assert page1.alertname == "Sev3CostAnomaly"
    assert page1.receiver == "minduel-sev3-sre-finance-ticket"
    roles = set(page1.payload["response"]["roles"])
    assert "sre" in roles
    assert "finance" in roles
    assert page1.payload["environment"] == env
    assert page1.payload["release"] == rel
    assert page1.payload["severity"] == "SEV-3"
    assert page1.payload["response"]["page"] == "ticket_and_notify"
    assert page1.payload["runbook_url"] == alert["annotations"]["runbook_url"]
    assert "cost-anomaly" in page1.payload["runbook_url"]
    assert router.page_count("Sev3CostAnomaly") == 1

    suppressed = router.inject_and_route(
        alert, environment=env, release=rel, signal=_log(alert, env, rel)
    )
    assert suppressed.kind == "suppressed"
    assert router.page_count("Sev3CostAnomaly") == 1

    page_other = router.inject_and_route(
        alert,
        environment=env,
        release="2026.07.26-cost.full.2",
        signal=_metric(alert, env, "2026.07.26-cost.full.2"),
    )
    assert page_other.kind == "page"
    assert router.page_count("Sev3CostAnomaly") == 2

    ack = router.acknowledge(page1.dedupe_key, actor="sre")
    assert ack.kind == "ack"
    assert ack.payload["ack_actor"] == "sre"

    recovery = router.recover(page1.dedupe_key)
    assert recovery.kind == "resolve"
    assert recovery.receiver == "recovery"
    assert page1.dedupe_key in router.resolved

    page_again = router.inject_and_route(
        alert, environment=env, release=rel, signal=_log(alert, env, rel)
    )
    assert page_again.kind == "page"
    assert router.page_count("Sev3CostAnomaly") == 3
