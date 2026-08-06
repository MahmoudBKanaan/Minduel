"""Structural tests for SEV-1 Prometheus/Minduel alert rule YAML (tickets 2108, 2110, 2112)."""

from __future__ import annotations

import pytest

from alert_support import assert_common_sev1_shape, load_alert

BATTLE = "sev1-battle-duplicate-finalisation.yaml"
SECURITY = "sev1-security-breach.yaml"
MODERATION = "sev1-moderation-critical-backlog.yaml"


@pytest.mark.parametrize("filename", [BATTLE, SECURITY, MODERATION])
def test_sev1_alert_common_shape(filename: str) -> None:
    alert = load_alert(filename)
    assert_common_sev1_shape(alert)


def test_battle_duplicate_finalisation_kill_switches_and_page() -> None:
    alert = load_alert(BATTLE)
    assert alert["alert_id"] == "SEV1-BATTLE-DUPLICATE-FINALISATION"
    assert alert["alertname"] == "Sev1BattleDuplicateFinalisation"
    switches = {s["id"] for s in alert["response"]["kill_switches"]}
    assert switches == {"progression", "new_battle"}
    assert alert["labels"]["kill_switch_progression"] == "true"
    assert alert["labels"]["kill_switch_new_battle"] == "true"
    assert alert["response"]["page"] == "immediately"
    assert "runbook_url" in alert["annotations"]
    assert "battle-duplicate-finalisation" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "minduel_battle_duplicate_finalisation_total" in expr
    assert "minduel_experience_unique_constraint_violations_total" in expr
    assert "environment" in expr and "release" in expr


def test_security_breach_pages_commander_security_privacy() -> None:
    alert = load_alert(SECURITY)
    assert alert["alert_id"] == "SEV1-SECURITY-BREACH"
    assert alert["alertname"] == "Sev1SecurityBreach"
    roles = set(alert["response"]["roles"])
    assert "incident_commander" in roles
    assert "security_oncall" in roles
    assert "privacy_oncall" in roles
    assert alert["labels"]["page_incident_commander"] == "true"
    assert alert["labels"]["page_security"] == "true"
    assert alert["labels"]["page_privacy"] == "true"
    assert "security-breach" in alert["annotations"]["runbook_url"]
    receivers = alert["routing"].get("extra_receivers") or []
    assert "security_oncall" in receivers
    assert "privacy_oncall" in receivers
    expr = alert["condition"]["expr"]
    assert "minduel_security_confirmed_breach_total" in expr
    assert "minduel_credential_compromise_confirmed_total" in expr


def test_moderation_critical_backlog_pages_trust_and_safety() -> None:
    alert = load_alert(MODERATION)
    assert alert["alert_id"] == "SEV1-MODERATION-CRITICAL-BACKLOG"
    assert alert["alertname"] == "Sev1ModerationCriticalBacklog"
    roles = set(alert["response"]["roles"])
    assert "trust_and_safety_lead" in roles
    assert alert["labels"]["page_trust_and_safety_lead"] == "true"
    assert alert["labels"].get("sla") == "critical_15m"
    assert "moderation-critical-backlog" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert 'severity="CRITICAL"' in expr or "severity=\"CRITICAL\"" in expr
    assert "sla_bucket" in expr
    assert "breached" in expr


@pytest.mark.parametrize("filename", [BATTLE, SECURITY, MODERATION])
def test_inject_signals_present_for_synthetic_tests(filename: str) -> None:
    alert = load_alert(filename)
    signals = alert["condition"].get("inject_signals") or []
    assert signals, f"{filename} needs inject_signals for synthetic tests"
    types = {s.get("type") for s in signals}
    assert "metric" in types
    assert "log" in types
