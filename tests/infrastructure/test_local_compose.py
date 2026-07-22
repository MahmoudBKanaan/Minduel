from pathlib import Path
import re

import yaml


ROOT = Path(__file__).resolve().parents[2]
COMPOSE_PATH = ROOT / "infrastructure" / "compose" / "compose.yaml"
ENV_PATH = ROOT / "infrastructure" / "compose" / ".env.example"
EXTENSIONS_PATH = ROOT / "infrastructure" / "postgres" / "init" / "001_extensions.sql"
EXPECTED_SERVICES = {
    "postgres",
    "redis",
    "livekit",
    "coturn",
    "backend",
    "admin-web",
    "mail-capture",
    "otel-collector",
    "prometheus",
    "grafana",
    "loki",
}


def load_compose() -> dict:
    return yaml.safe_load(COMPOSE_PATH.read_text(encoding="utf-8"))


def test_compose_declares_required_pinned_services() -> None:
    services = load_compose()["services"]
    assert set(services) == EXPECTED_SERVICES
    for name, service in services.items():
        image = service["image"]
        assert ":" in image.rsplit("/", 1)[-1], f"{name} image is unpinned"
        assert not re.search(r"(?i)(latest|snapshot|\+$)", image)


def test_stateful_and_application_services_have_required_controls() -> None:
    compose = load_compose()
    services = compose["services"]
    assert services["postgres"]["healthcheck"]
    assert services["redis"]["healthcheck"]
    assert services["backend"]["depends_on"]["postgres"]["condition"] == "service_healthy"
    assert compose["networks"]["data"]["internal"] is True
    assert compose["networks"]["observability"]["internal"] is True
    for service in services.values():
        for port in service.get("ports", []):
            assert str(port).startswith("127.0.0.1:")


def test_example_environment_contains_synthetic_local_values_only() -> None:
    entries = {}
    for line in ENV_PATH.read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            key, value = line.split("=", 1)
            entries[key] = value
    assert entries
    assert all("local" in value or value.startswith("synthetic-") for value in entries.values())
    assert all("prod" not in value.lower() for value in entries.values())


def test_only_kb_approved_postgres_extensions_are_enabled() -> None:
    sql = EXTENSIONS_PATH.read_text(encoding="utf-8")
    enabled = set(re.findall(r"CREATE\s+EXTENSION\s+IF\s+NOT\s+EXISTS\s+(\w+)", sql, re.I))
    assert enabled == {"vector", "pgcrypto"}
