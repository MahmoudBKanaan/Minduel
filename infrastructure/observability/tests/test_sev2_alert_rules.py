"""Structural tests for SEV-2 alert rule YAML (tickets 2114, 2116, 2118)."""

from __future__ import annotations

import pytest

from alert_support import assert_common_sev2_shape, load_alert

API = "sev2-api-availability.yaml"
MEDIA = "sev2-media-join.yaml"
DATABASE = "sev2-database-saturation.yaml"
REDIS = "sev2-redis-failure.yaml"
DELETION = "sev2-deletion-failure.yaml"


@pytest.mark.parametrize("filename", [API, MEDIA, DATABASE, REDIS, DELETION])
def test_sev2_alert_common_shape(filename: str) -> None:
    alert = load_alert(filename)
    assert_common_sev2_shape(alert)


def test_api_availability_pages_application_oncall() -> None:
    alert = load_alert(API)
    assert alert["alert_id"] == "SEV2-API-AVAILABILITY"
    assert alert["alertname"] == "Sev2ApiAvailability"
    assert "application_oncall" in alert["response"]["roles"]
    assert alert["labels"]["page_application_oncall"] == "true"
    assert "api-availability" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "http_server_requests" in expr
    assert "0.99" in expr
    assert "environment" in expr and "release" in expr
    assert alert["routing"]["receiver"] == "minduel-sev2-application-pager"


def test_media_join_pages_media_oncall() -> None:
    alert = load_alert(MEDIA)
    assert alert["alert_id"] == "SEV2-MEDIA-JOIN"
    assert alert["alertname"] == "Sev2MediaJoin"
    assert "media_oncall" in alert["response"]["roles"]
    assert alert["labels"]["page_media_oncall"] == "true"
    assert "media-join" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "media_join_total" in expr
    assert "ge_10s" in expr or "3_10s" in expr
    assert "failure" in expr
    assert alert["routing"]["receiver"] == "minduel-sev2-media-pager"


def test_database_saturation_pages_database_and_application() -> None:
    alert = load_alert(DATABASE)
    assert alert["alert_id"] == "SEV2-DATABASE-SATURATION"
    assert alert["alertname"] == "Sev2DatabaseSaturation"
    roles = set(alert["response"]["roles"])
    assert "database_oncall" in roles
    assert "application_oncall" in roles
    assert alert["labels"]["page_database_oncall"] == "true"
    assert alert["labels"]["page_application_oncall"] == "true"
    assert "database-saturation" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "database_pool_total" in expr
    assert "lock" in expr.lower() or "minduel_database_lock_contention_total" in expr
    assert alert["routing"]["receiver"] == "minduel-sev2-database-application-pager"


def test_redis_failure_pages_matchmaking_oncall() -> None:
    alert = load_alert(REDIS)
    assert alert["alert_id"] == "SEV2-REDIS-FAILURE"
    assert alert["alertname"] == "Sev2RedisFailure"
    assert "matchmaking_oncall" in alert["response"]["roles"]
    assert alert["labels"]["page_matchmaking_oncall"] == "true"
    assert "redis-failure" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "redis_operations_total" in expr or "minduel_redis_failover_total" in expr
    assert "environment" in expr and "release" in expr
    assert alert["routing"]["receiver"] == "minduel-sev2-matchmaking-pager"


def test_deletion_failure_pages_privacy_oncall() -> None:
    alert = load_alert(DELETION)
    assert alert["alert_id"] == "SEV2-DELETION-FAILURE"
    assert alert["alertname"] == "Sev2DeletionFailure"
    assert "privacy_oncall" in alert["response"]["roles"]
    assert alert["labels"]["page_privacy_oncall"] == "true"
    assert "deletion-failure" in alert["annotations"]["runbook_url"]
    expr = alert["condition"]["expr"]
    assert "privacy_requests_total" in expr or "minduel_deletion_failure_total" in expr
    assert "DELETION" in expr or "deletion" in expr.lower()
    assert alert["routing"]["receiver"] == "minduel-sev2-privacy-pager"


@pytest.mark.parametrize("filename", [API, MEDIA, DATABASE, REDIS, DELETION])
def test_sev2_inject_signals_present(filename: str) -> None:
    alert = load_alert(filename)
    signals = alert["condition"].get("inject_signals") or []
    assert signals
    types = {s.get("type") for s in signals}
    assert "metric" in types
    assert "log" in types
