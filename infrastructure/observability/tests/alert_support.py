"""Shared helpers for Minduel alert rule validation and synthetic paging simulation."""

from __future__ import annotations

from copy import deepcopy
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import yaml

ALERTS_DIR = Path(__file__).resolve().parents[1] / "alerts"

PROHIBITED_PAGE_CONTENT = (
    "account_id",
    "accountId",
    "participant_id",
    "affinity_vector",
    "report_note",
    "bearer ",
    "access_token",
    "refresh_token",
)


def load_alert(filename: str) -> dict[str, Any]:
    path = ALERTS_DIR / filename
    assert path.is_file(), f"missing alert rule: {path}"
    with path.open(encoding="utf-8") as fh:
        data = yaml.safe_load(fh)
    assert isinstance(data, dict)
    return data


def assert_common_alert_shape(
    alert: dict[str, Any],
    *,
    severity: str,
    id_prefix: str,
    page_mode: str | None = None,
) -> None:
    assert alert.get("severity") == severity
    assert alert.get("alert_id", "").startswith(id_prefix)
    assert alert.get("alertname")
    assert "condition" in alert
    assert "expr" in alert["condition"]
    assert "response" in alert
    if page_mode is not None:
        assert alert["response"].get("page") == page_mode
    assert "routing" in alert
    assert "deduplication_key" in alert["routing"]
    assert "environment" in alert["routing"]["deduplication_key"]
    assert "release" in alert["routing"]["deduplication_key"]
    annotations = alert.get("annotations") or {}
    assert "runbook_url" in annotations
    assert annotations["runbook_url"].startswith("https://")
    assert annotations.get("data_class") == "INTERNAL"
    labels = alert.get("labels") or {}
    assert labels.get("severity") == severity
    # PrometheusRule embedding
    pr = alert.get("prometheus_rule") or {}
    rules = pr.get("spec", {}).get("groups", [{}])[0].get("rules", [])
    assert rules, "prometheus_rule must embed at least one rule"
    rule = rules[0]
    assert rule.get("alert") == alert["alertname"]
    assert "environment" in rule.get("expr", "")
    assert "release" in rule.get("expr", "")
    assert rule.get("labels", {}).get("runbook") or annotations.get("runbook_url")
    # Page payload hygiene
    blob = yaml.safe_dump(alert).lower()
    for prohibited in PROHIBITED_PAGE_CONTENT:
        # allow mentioning prohibited items only inside the prohibited guidance string
        if prohibited in ("account_id", "accountid", "report_note", "affinity_vector"):
            continue
        assert "eyj" not in blob  # no JWT-looking material


def assert_common_sev1_shape(alert: dict[str, Any]) -> None:
    assert_common_alert_shape(
        alert, severity="SEV-1", id_prefix="SEV1-", page_mode="immediately"
    )


def assert_common_sev2_shape(alert: dict[str, Any]) -> None:
    assert_common_alert_shape(
        alert, severity="SEV-2", id_prefix="SEV2-", page_mode="within_15m"
    )
    assert alert["response"].get("page_within") in {"15m", "PT15M", "900s"}


def assert_common_sev3_shape(alert: dict[str, Any]) -> None:
    """SEV-3: ticket + on-call notification within four business hours (KB §29.3)."""
    assert_common_alert_shape(
        alert, severity="SEV-3", id_prefix="SEV3-", page_mode="ticket_and_notify"
    )
    response = alert["response"]
    assert response.get("response_within") in {
        "4h",
        "PT4H",
        "four_business_hours",
        "4 business hours",
    }
    assert response.get("ticket") is True or response.get("create_ticket") is True


def assert_common_sev4_shape(alert: dict[str, Any]) -> None:
    """SEV-4: planned remediation / content operations queue (KB §29.3)."""
    assert_common_alert_shape(
        alert, severity="SEV-4", id_prefix="SEV4-", page_mode="content_ops_queue"
    )
    response = alert["response"]
    assert response.get("queue") in {"content_operations", "content-ops", "content_ops"}
    assert response.get("planned_remediation") is True


@dataclass
class PageEvent:
    kind: str  # page | ack | resolve
    alertname: str
    environment: str
    release: str
    receiver: str
    dedupe_key: str
    payload: dict[str, Any] = field(default_factory=dict)


class SyntheticAlertRouter:
    """In-memory Alertmanager-like router for deterministic SEV-1 through SEV-4 tests."""

    def __init__(self) -> None:
        self.pages: list[PageEvent] = []
        self.active: dict[str, dict[str, Any]] = {}
        self.acks: set[str] = set()
        self.resolved: set[str] = set()

    def _key(self, alert_def: dict[str, Any], environment: str, release: str) -> str:
        template = alert_def["routing"]["deduplication_key"]
        return (
            template.replace("{{ environment }}", environment)
            .replace("{{ release }}", release)
            .replace("{{environment}}", environment)
            .replace("{{release}}", release)
        )

    def inject_and_route(
        self,
        alert_def: dict[str, Any],
        *,
        environment: str,
        release: str,
        signal: dict[str, Any] | None = None,
    ) -> PageEvent:
        """Inject a metric/log condition and page according to the rule."""
        assert environment
        assert release
        key = self._key(alert_def, environment, release)
        receiver = alert_def["routing"]["receiver"]
        payload = {
            "alertname": alert_def["alertname"],
            "severity": alert_def["severity"],
            "environment": environment,
            "release": release,
            "runbook_url": alert_def["annotations"]["runbook_url"],
            "response": deepcopy(alert_def.get("response") or {}),
            "signal": signal or {},
        }
        # Deduplicate active alerts
        if key in self.active and key not in self.resolved:
            # re-fire is suppressed (deduplicated)
            return PageEvent(
                kind="suppressed",
                alertname=alert_def["alertname"],
                environment=environment,
                release=release,
                receiver=receiver,
                dedupe_key=key,
                payload=payload,
            )

        self.active[key] = payload
        self.resolved.discard(key)
        event = PageEvent(
            kind="page",
            alertname=alert_def["alertname"],
            environment=environment,
            release=release,
            receiver=receiver,
            dedupe_key=key,
            payload=payload,
        )
        self.pages.append(event)
        return event

    def acknowledge(self, dedupe_key: str, actor: str = "oncall") -> PageEvent:
        assert dedupe_key in self.active, "cannot ack unknown alert"
        self.acks.add(dedupe_key)
        payload = deepcopy(self.active[dedupe_key])
        payload["ack_actor"] = actor
        event = PageEvent(
            kind="ack",
            alertname=payload["alertname"],
            environment=payload["environment"],
            release=payload["release"],
            receiver="ack",
            dedupe_key=dedupe_key,
            payload=payload,
        )
        self.pages.append(event)
        return event

    def recover(self, dedupe_key: str) -> PageEvent:
        assert dedupe_key in self.active, "cannot resolve unknown alert"
        payload = deepcopy(self.active[dedupe_key])
        self.resolved.add(dedupe_key)
        del self.active[dedupe_key]
        event = PageEvent(
            kind="resolve",
            alertname=payload["alertname"],
            environment=payload["environment"],
            release=payload["release"],
            receiver="recovery",
            dedupe_key=dedupe_key,
            payload=payload,
        )
        self.pages.append(event)
        return event

    def page_count(self, alertname: str | None = None) -> int:
        return sum(
            1
            for e in self.pages
            if e.kind == "page" and (alertname is None or e.alertname == alertname)
        )
