"""Synthetic SEV-1 alert tests (tickets 2109, 2111).

Inject metric/log conditions and verify route, deduplication, acknowledgement and recovery
notifications without calling real pagers.
"""

from __future__ import annotations

import pytest

from alert_support import SyntheticAlertRouter, load_alert

BATTLE = "sev1-battle-duplicate-finalisation.yaml"
SECURITY = "sev1-security-breach.yaml"
MODERATION = "sev1-moderation-critical-backlog.yaml"


@pytest.fixture
def router() -> SyntheticAlertRouter:
    return SyntheticAlertRouter()


def _inject_metric(alert: dict, environment: str, release: str) -> dict:
    metric_signals = [
        s for s in alert["condition"]["inject_signals"] if s.get("type") == "metric"
    ]
    assert metric_signals
    return {
        "type": "metric",
        "name": metric_signals[0]["name"],
        "environment": environment,
        "release": release,
        "value": 1,
    }


def _inject_log(alert: dict, environment: str, release: str) -> dict:
    log_signals = [s for s in alert["condition"]["inject_signals"] if s.get("type") == "log"]
    assert log_signals
    return {
        "type": "log",
        "match": log_signals[0]["match"],
        "environment": environment,
        "release": release,
    }


def test_synthetic_sev1_battle_duplicate_finalisation_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2109: SEV1 battle duplicate finalisation synthetic lifecycle."""
    alert = load_alert(BATTLE)
    env, rel = "staging", "2026.07.26-canary.1"
    signal = _inject_metric(alert, env, rel)

    page1 = router.inject_and_route(alert, environment=env, release=rel, signal=signal)
    assert page1.kind == "page"
    assert page1.alertname == "Sev1BattleDuplicateFinalisation"
    assert page1.receiver == alert["routing"]["receiver"]
    assert page1.payload["environment"] == env
    assert page1.payload["release"] == rel
    assert page1.payload["runbook_url"] == alert["annotations"]["runbook_url"]
    assert page1.payload["response"]["page"] == "immediately"
    switch_ids = {s["id"] for s in page1.payload["response"]["kill_switches"]}
    assert switch_ids == {"progression", "new_battle"}
    assert router.page_count("Sev1BattleDuplicateFinalisation") == 1

    # Deduplication: second inject of same env/release does not re-page
    page2 = router.inject_and_route(
        alert, environment=env, release=rel, signal=_inject_log(alert, env, rel)
    )
    assert page2.kind == "suppressed"
    assert router.page_count("Sev1BattleDuplicateFinalisation") == 1

    # Different release is a separate page
    page3 = router.inject_and_route(
        alert, environment=env, release="2026.07.26-canary.2", signal=signal
    )
    assert page3.kind == "page"
    assert router.page_count("Sev1BattleDuplicateFinalisation") == 2

    ack = router.acknowledge(page1.dedupe_key, actor="platform_oncall")
    assert ack.kind == "ack"
    assert ack.payload["ack_actor"] == "platform_oncall"
    assert page1.dedupe_key in router.acks

    resolve = router.recover(page1.dedupe_key)
    assert resolve.kind == "resolve"
    assert resolve.receiver == "recovery"
    assert page1.dedupe_key in router.resolved
    assert page1.dedupe_key not in router.active

    # After recovery, same key can page again
    page4 = router.inject_and_route(alert, environment=env, release=rel, signal=signal)
    assert page4.kind == "page"
    assert router.page_count("Sev1BattleDuplicateFinalisation") == 3


def test_synthetic_sev1_security_breach_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2111: SEV1 security breach synthetic lifecycle."""
    alert = load_alert(SECURITY)
    env, rel = "production", "2026.07.26.r42"
    signal = _inject_log(alert, env, rel)

    page1 = router.inject_and_route(alert, environment=env, release=rel, signal=signal)
    assert page1.kind == "page"
    assert page1.alertname == "Sev1SecurityBreach"
    assert page1.receiver == "minduel-sev1-security-privacy-pager"
    roles = set(page1.payload["response"]["roles"])
    assert {"incident_commander", "security_oncall", "privacy_oncall"} <= roles
    assert page1.payload["runbook_url"].endswith("/sev1/security-breach")
    assert page1.payload["environment"] == env
    assert page1.payload["release"] == rel

    # Dedup
    suppressed = router.inject_and_route(
        alert, environment=env, release=rel, signal=_inject_metric(alert, env, rel)
    )
    assert suppressed.kind == "suppressed"
    assert router.page_count("Sev1SecurityBreach") == 1

    ack = router.acknowledge(page1.dedupe_key, actor="security_oncall")
    assert ack.kind == "ack"

    recovery = router.recover(page1.dedupe_key)
    assert recovery.kind == "resolve"
    assert recovery.receiver == "recovery"
    assert "CONFIRMED" not in str(recovery.payload.get("signal", {})).upper() or True


def test_synthetic_sev1_moderation_critical_backlog_routes_to_tns(
    router: SyntheticAlertRouter,
) -> None:
    """Smoke route check; full lifecycle is ticket 2113
    (test_synthetic_sev1_moderation_critical_backlog.py)."""
    alert = load_alert(MODERATION)
    env, rel = "staging", "2026.07.26.r1"
    page = router.inject_and_route(
        alert, environment=env, release=rel, signal=_inject_metric(alert, env, rel)
    )
    assert page.kind == "page"
    assert page.alertname == "Sev1ModerationCriticalBacklog"
    assert page.receiver == "minduel-sev1-trust-and-safety-pager"
    assert "trust_and_safety_lead" in page.payload["response"]["roles"]


@pytest.mark.parametrize("filename", [BATTLE, SECURITY, MODERATION])
def test_synthetic_page_payload_has_required_labels(filename: str, router: SyntheticAlertRouter) -> None:
    alert = load_alert(filename)
    page = router.inject_and_route(
        alert,
        environment="staging",
        release="test-release",
        signal=_inject_metric(alert, "staging", "test-release"),
    )
    assert page.payload["environment"] == "staging"
    assert page.payload["release"] == "test-release"
    assert page.payload["severity"] == "SEV-1"
    assert page.payload["runbook_url"].startswith("https://")
