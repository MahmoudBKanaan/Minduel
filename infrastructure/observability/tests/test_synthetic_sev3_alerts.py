"""Synthetic SEV-3 alert tests (tickets 2125, 2127).

Inject metric/log conditions; verify route, deduplication, acknowledgement and recovery
notifications without calling real pagers. SEV-3 uses ticket_and_notify (not immediate page).
"""

from __future__ import annotations

import pytest

from alert_support import SyntheticAlertRouter, load_alert

ERROR_RATE = "sev3-error-rate.yaml"
QUEUE = "sev3-queue-starvation.yaml"
COST = "sev3-cost-anomaly.yaml"


@pytest.fixture
def router() -> SyntheticAlertRouter:
    return SyntheticAlertRouter()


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


def _full_lifecycle(
    router: SyntheticAlertRouter,
    *,
    filename: str,
    alertname: str,
    receiver: str,
    expected_roles: set[str],
    environment: str,
    release: str,
    ack_actor: str,
) -> None:
    alert = load_alert(filename)
    page1 = router.inject_and_route(
        alert, environment=environment, release=release, signal=_metric(alert, environment, release)
    )
    assert page1.kind == "page"
    assert page1.alertname == alertname
    assert page1.receiver == receiver
    assert expected_roles <= set(page1.payload["response"]["roles"])
    assert page1.payload["environment"] == environment
    assert page1.payload["release"] == release
    assert page1.payload["severity"] == "SEV-3"
    assert page1.payload["response"]["page"] == "ticket_and_notify"
    assert page1.payload["response"].get("ticket") is True
    assert page1.payload["runbook_url"] == alert["annotations"]["runbook_url"]
    assert router.page_count(alertname) == 1

    suppressed = router.inject_and_route(
        alert, environment=environment, release=release, signal=_log(alert, environment, release)
    )
    assert suppressed.kind == "suppressed"
    assert router.page_count(alertname) == 1

    other_release = release + ".b"
    page2 = router.inject_and_route(
        alert,
        environment=environment,
        release=other_release,
        signal=_metric(alert, environment, other_release),
    )
    assert page2.kind == "page"
    assert router.page_count(alertname) == 2

    ack = router.acknowledge(page1.dedupe_key, actor=ack_actor)
    assert ack.kind == "ack"
    assert ack.payload["ack_actor"] == ack_actor

    recovery = router.recover(page1.dedupe_key)
    assert recovery.kind == "resolve"
    assert recovery.receiver == "recovery"
    assert page1.dedupe_key in router.resolved

    page_again = router.inject_and_route(
        alert, environment=environment, release=release, signal=_log(alert, environment, release)
    )
    assert page_again.kind == "page"
    assert router.page_count(alertname) == 3


def test_synthetic_sev3_error_rate_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2125: SEV3 error rate synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=ERROR_RATE,
        alertname="Sev3ErrorRate",
        receiver="minduel-sev3-application-ticket",
        expected_roles={"application_oncall"},
        environment="staging",
        release="2026.07.26-err.1",
        ack_actor="application_oncall",
    )


def test_synthetic_sev3_queue_starvation_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2127: SEV3 queue starvation synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=QUEUE,
        alertname="Sev3QueueStarvation",
        receiver="minduel-sev3-product-sre-ticket",
        expected_roles={"product", "sre"},
        environment="production",
        release="2026.07.26-queue.1",
        ack_actor="sre",
    )


def test_synthetic_sev3_cost_anomaly_routes_sre_finance(
    router: SyntheticAlertRouter,
) -> None:
    """Smoke routing for cost anomaly; full lifecycle is ticket 2129
    (test_synthetic_sev3_cost_anomaly.py)."""
    alert = load_alert(COST)
    env, rel = "staging", "2026.07.26-cost.1"
    page = router.inject_and_route(
        alert, environment=env, release=rel, signal=_metric(alert, env, rel)
    )
    assert page.kind == "page"
    assert page.alertname == "Sev3CostAnomaly"
    assert page.receiver == "minduel-sev3-sre-finance-ticket"
    assert {"sre", "finance"} <= set(page.payload["response"]["roles"])
