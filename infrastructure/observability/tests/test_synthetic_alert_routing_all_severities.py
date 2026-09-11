from __future__ import annotations

import pytest

from alert_support import SyntheticAlertRouter


@pytest.mark.parametrize(
    ("severity", "receiver"),
    (
        ("SEV-1", "local-critical"),
        ("SEV-2", "local-urgent"),
        ("SEV-3", "local-notify"),
        ("SEV-4", "local-queue"),
    ),
)
def test_router_preserves_alert_severity(severity: str, receiver: str) -> None:
    alert = {
        "alertname": f"Synthetic{severity.replace('-', '')}",
        "severity": severity,
        "annotations": {"runbook_url": "https://runbooks.minduel.example/local"},
        "routing": {
            "receiver": receiver,
            "deduplication_key": "synthetic:{{ environment }}:{{ release }}",
        },
        "response": {"page": "synthetic"},
    }

    event = SyntheticAlertRouter().inject_and_route(
        alert, environment="local", release="local"
    )

    assert event.payload["severity"] == severity
    assert event.receiver == receiver
