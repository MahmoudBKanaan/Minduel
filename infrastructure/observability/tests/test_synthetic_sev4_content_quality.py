"""Ticket 2131: synthetic alert test for SEV4 content quality.

Inject metric/log condition; verify route, deduplication, acknowledgement and recovery notification.
"""

from __future__ import annotations

from alert_support import SyntheticAlertRouter, load_alert

CONTENT = "sev4-content-quality.yaml"


def _metric(alert: dict, environment: str, release: str) -> dict:
    metric_signals = [s for s in alert["condition"]["inject_signals"] if s.get("type") == "metric"]
    return {
        "type": "metric",
        "name": metric_signals[0]["name"],
        "environment": environment,
        "release": release,
        "value": 1,
    }


def _log(alert: dict, environment: str, release: str) -> dict:
    log_signals = [s for s in alert["condition"]["inject_signals"] if s.get("type") == "log"]
    return {
        "type": "log",
        "match": log_signals[0]["match"],
        "environment": environment,
        "release": release,
    }


def test_synthetic_sev4_content_quality_route_dedupe_ack_recover() -> None:
    router = SyntheticAlertRouter()
    alert = load_alert(CONTENT)
    env, rel = "staging", "2026.07.26-content.1"

    page1 = router.inject_and_route(
        alert, environment=env, release=rel, signal=_metric(alert, env, rel)
    )
    assert page1.kind == "page"
    assert page1.alertname == "Sev4ContentQuality"
    assert page1.receiver == "minduel-sev4-content-operations-queue"
    assert "content_operations" in page1.payload["response"]["roles"]
    assert page1.payload["response"]["page"] == "content_ops_queue"
    assert page1.payload["environment"] == env
    assert page1.payload["release"] == rel
    assert page1.payload["severity"] == "SEV-4"
    assert "content-quality" in page1.payload["runbook_url"]

    assert (
        router.inject_and_route(
            alert, environment=env, release=rel, signal=_log(alert, env, rel)
        ).kind
        == "suppressed"
    )
    assert router.page_count("Sev4ContentQuality") == 1

    page2 = router.inject_and_route(
        alert,
        environment=env,
        release="2026.07.26-content.2",
        signal=_metric(alert, env, "2026.07.26-content.2"),
    )
    assert page2.kind == "page"

    ack = router.acknowledge(page1.dedupe_key, actor="content_operations")
    assert ack.kind == "ack"
    recovery = router.recover(page1.dedupe_key)
    assert recovery.kind == "resolve"
    assert recovery.receiver == "recovery"

    assert (
        router.inject_and_route(
            alert, environment=env, release=rel, signal=_log(alert, env, rel)
        ).kind
        == "page"
    )
