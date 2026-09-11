from __future__ import annotations

from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[3]
COMPOSE = ROOT / "infrastructure" / "compose" / "compose.yaml"
PROMETHEUS = ROOT / "infrastructure" / "prometheus" / "prometheus.yml"
LOCAL_RULES = ROOT / "infrastructure" / "prometheus" / "rules" / "local-alerts.yml"


def test_grafana_provisions_datasources_and_all_dashboards() -> None:
    compose = yaml.safe_load(COMPOSE.read_text(encoding="utf-8"))
    volumes = set(compose["services"]["grafana"]["volumes"])
    assert "./config/grafana-datasources.yaml:/etc/grafana/provisioning/datasources/datasources.yaml:ro" in volumes
    assert "./config/grafana-dashboards.yaml:/etc/grafana/provisioning/dashboards/dashboards.yaml:ro" in volumes
    assert "../observability/dashboards:/var/lib/grafana/dashboards/minduel:ro" in volumes

    provider = yaml.safe_load(
        (ROOT / "infrastructure" / "compose" / "config" / "grafana-dashboards.yaml")
        .read_text(encoding="utf-8")
    )
    assert provider["providers"][0]["options"]["path"] == "/var/lib/grafana/dashboards/minduel"


def test_prometheus_loads_every_required_local_alert() -> None:
    prometheus = yaml.safe_load(PROMETHEUS.read_text(encoding="utf-8"))
    assert "/etc/prometheus/rules/*.yml" in prometheus["rule_files"]
    rules = yaml.safe_load(LOCAL_RULES.read_text(encoding="utf-8"))
    names = {
        rule["alert"]
        for group in rules["groups"]
        for rule in group["rules"]
    }
    assert names == {
        "MinduelBackendDown",
        "MinduelDatabaseFailure",
        "MinduelRedisFailure",
        "MinduelMigrationFailure",
        "MinduelWebSocketErrorsOrReconnectSpike",
        "MinduelQueueDeadlock",
        "MinduelLiveKitJoinFailure",
        "MinduelTurnFailure",
        "MinduelRoomLeak",
        "MinduelDeletionFailure",
        "MinduelDiskExhaustion",
    }
    for group in rules["groups"]:
        for rule in group["rules"]:
            assert rule["labels"]["severity"] in {"SEV-1", "SEV-2", "SEV-3", "SEV-4"}
            assert rule["labels"]["environment"] == "local"
            assert rule["annotations"]["runbook"].startswith("https://")
