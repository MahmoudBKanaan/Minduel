"""Synthetic SEV-2 alert tests (tickets 2115, 2117).

Inject metric/log conditions; verify route, deduplication, acknowledgement and recovery
notifications without calling real pagers.
"""

from __future__ import annotations

import pytest

from alert_support import SyntheticAlertRouter, load_alert

API = "sev2-api-availability.yaml"
MEDIA = "sev2-media-join.yaml"
DATABASE = "sev2-database-saturation.yaml"
REDIS = "sev2-redis-failure.yaml"
DELETION = "sev2-deletion-failure.yaml"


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
    assert page1.payload["severity"] == "SEV-2"
    assert page1.payload["runbook_url"] == alert["annotations"]["runbook_url"]
    assert page1.payload["response"]["page"] == "within_15m"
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


def test_synthetic_sev2_api_availability_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2115: SEV2 API availability synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=API,
        alertname="Sev2ApiAvailability",
        receiver="minduel-sev2-application-pager",
        expected_roles={"application_oncall"},
        environment="staging",
        release="2026.07.26-api.1",
        ack_actor="application_oncall",
    )


def test_synthetic_sev2_media_join_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2117: SEV2 media join synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=MEDIA,
        alertname="Sev2MediaJoin",
        receiver="minduel-sev2-media-pager",
        expected_roles={"media_oncall"},
        environment="production",
        release="2026.07.26-media.3",
        ack_actor="media_oncall",
    )


def test_synthetic_sev2_database_saturation_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2119: SEV2 database saturation full synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=DATABASE,
        alertname="Sev2DatabaseSaturation",
        receiver="minduel-sev2-database-application-pager",
        expected_roles={"database_oncall", "application_oncall"},
        environment="staging",
        release="2026.07.26-db.1",
        ack_actor="database_oncall",
    )


def test_synthetic_sev2_redis_failure_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2121: SEV2 Redis failure synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=REDIS,
        alertname="Sev2RedisFailure",
        receiver="minduel-sev2-matchmaking-pager",
        expected_roles={"matchmaking_oncall"},
        environment="production",
        release="2026.07.26-redis.2",
        ack_actor="matchmaking_oncall",
    )


def test_synthetic_sev2_deletion_failure_route_dedupe_ack_recover(
    router: SyntheticAlertRouter,
) -> None:
    """Ticket 2123: SEV2 deletion failure full synthetic lifecycle."""
    _full_lifecycle(
        router,
        filename=DELETION,
        alertname="Sev2DeletionFailure",
        receiver="minduel-sev2-privacy-pager",
        expected_roles={"privacy_oncall"},
        environment="staging",
        release="2026.07.26-privacy.1",
        ack_actor="privacy_oncall",
    )
