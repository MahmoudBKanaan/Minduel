"""Ticket 2113: synthetic alert test for SEV1 moderation critical backlog.

Inject metric/log condition; verify route, deduplication, acknowledgement and recovery notification.
"""

from __future__ import annotations

from alert_support import SyntheticAlertRouter, load_alert

MODERATION = "sev1-moderation-critical-backlog.yaml"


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


def test_synthetic_sev1_moderation_critical_backlog_full_lifecycle() -> None:
    router = SyntheticAlertRouter()
    alert = load_alert(MODERATION)
    env, rel = "staging", "2026.07.26.tns.1"

    page1 = router.inject_and_route(
        alert, environment=env, release=rel, signal=_metric(alert, env, rel)
    )
    assert page1.kind == "page"
    assert page1.alertname == "Sev1ModerationCriticalBacklog"
    assert page1.receiver == "minduel-sev1-trust-and-safety-pager"
    assert "trust_and_safety_lead" in page1.payload["response"]["roles"]
    assert page1.payload["environment"] == env
    assert page1.payload["release"] == rel
    assert page1.payload["severity"] == "SEV-1"
    assert page1.payload["runbook_url"] == alert["annotations"]["runbook_url"]
    assert "moderation-critical-backlog" in page1.payload["runbook_url"]
    assert router.page_count("Sev1ModerationCriticalBacklog") == 1

    # Deduplication: same env/release does not re-page
    suppressed = router.inject_and_route(
        alert, environment=env, release=rel, signal=_log(alert, env, rel)
    )
    assert suppressed.kind == "suppressed"
    assert suppressed.dedupe_key == page1.dedupe_key
    assert router.page_count("Sev1ModerationCriticalBacklog") == 1

    # Different release pages separately
    page_other = router.inject_and_route(
        alert,
        environment=env,
        release="2026.07.26.tns.2",
        signal=_metric(alert, env, "2026.07.26.tns.2"),
    )
    assert page_other.kind == "page"
    assert router.page_count("Sev1ModerationCriticalBacklog") == 2

    ack = router.acknowledge(page1.dedupe_key, actor="trust_and_safety_lead")
    assert ack.kind == "ack"
    assert ack.payload["ack_actor"] == "trust_and_safety_lead"
    assert page1.dedupe_key in router.acks

    recovery = router.recover(page1.dedupe_key)
    assert recovery.kind == "resolve"
    assert recovery.receiver == "recovery"
    assert page1.dedupe_key in router.resolved
    assert page1.dedupe_key not in router.active

    # After recovery, can page again
    page_again = router.inject_and_route(
        alert, environment=env, release=rel, signal=_log(alert, env, rel)
    )
    assert page_again.kind == "page"
    assert router.page_count("Sev1ModerationCriticalBacklog") == 3
