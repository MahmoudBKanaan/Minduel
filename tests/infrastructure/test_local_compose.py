from pathlib import Path
import re

import yaml


ROOT = Path(__file__).resolve().parents[2]
COMPOSE_PATH = ROOT / "infrastructure" / "compose" / "compose.yaml"
ENV_PATH = ROOT / "infrastructure" / "compose" / ".env.local.example"
EXTENSIONS_PATH = ROOT / "infrastructure" / "postgres" / "init" / "001_extensions.sql"
EXPECTED_SERVICES = {
    "postgres",
    "redis",
    "livekit",
    "coturn",
    "backend",
    "admin-web",
    "reverse-proxy",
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
    assert "postgres-data:/var/lib/postgresql" in services["postgres"]["volumes"]
    assert services["redis"]["healthcheck"]
    assert services["backend"]["depends_on"]["postgres"]["condition"] == "service_healthy"
    assert compose["networks"]["data"]["internal"] is True
    assert compose["networks"]["observability"]["internal"] is True
    assert compose["networks"]["host-access"].get("internal", False) is False
    assert "host-access" in services["backend"]["networks"]
    assert "host-access" in services["admin-web"]["networks"]
    for service in services.values():
        for port in service.get("ports", []):
            assert str(port).startswith("127.0.0.1:")
        if service.get("ports"):
            assert "host-access" in service["networks"] or "media" in service["networks"]


def test_compose_is_authoritative_and_application_images_are_always_buildable() -> None:
    compose = load_compose()
    text = COMPOSE_PATH.read_text(encoding="utf-8")
    assert "Authoritative local stack definition" in text
    assert compose["name"] == "minduel-local"
    assert compose["services"]["backend"]["build"] == {
        "context": "../../backend",
        "dockerfile": "application/Dockerfile",
    }
    assert compose["services"]["admin-web"]["build"] == {
        "context": "../..",
        "dockerfile": "admin-web/Dockerfile",
    }
    lifecycle = (ROOT / "scripts" / "local_stack.py").read_text(encoding="utf-8")
    assert 'compose("build", "backend", "admin-web")' in lifecycle


def test_backend_database_and_redis_use_real_spring_runtime_bindings() -> None:
    environment = load_compose()["services"]["backend"]["environment"]
    assert environment["SPRING_DATASOURCE_URL"].startswith("jdbc:postgresql://postgres:5432/")
    assert environment["SPRING_DATASOURCE_USERNAME"] == "${POSTGRES_USER:?Generate .env.local from .env.local.example}"
    assert environment["SPRING_DATASOURCE_PASSWORD"] == "${POSTGRES_PASSWORD:?Generate .env.local from .env.local.example}"
    assert environment["SPRING_DATA_REDIS_HOST"] == "redis"
    assert str(environment["SPRING_DATA_REDIS_PORT"]) == "6379"
    assert environment["SPRING_DATA_REDIS_PASSWORD"] == "${REDIS_PASSWORD:?Generate .env.local from .env.local.example}"
    assert str(environment["SPRING_DATA_REDIS_SSL_ENABLED"]).lower() == "false"
    assert str(environment["SPRING_DATA_REDIS_DATABASE"]) == "0"


def test_backend_health_proxy_and_published_ports_use_container_port_8080() -> None:
    services = load_compose()["services"]
    assert services["backend"]["environment"]["SERVER_PORT"] == "8080"
    assert services["backend"]["ports"] == ["127.0.0.1:8080:8080"]
    backend_probe = " ".join(services["backend"]["healthcheck"]["test"])
    assert "127.0.0.1:8080/actuator/health/readiness" in backend_probe
    assert services["admin-web"]["ports"] == ["127.0.0.1:4173:8080"]
    assert services["admin-web"]["depends_on"]["backend"]["condition"] == "service_healthy"
    nginx = (ROOT / "admin-web" / "container" / "nginx.conf").read_text(encoding="utf-8")
    assert "listen 8080;" in nginx
    assert "location /v1/" in nginx
    assert "proxy_pass http://backend:8080;" in nginx


def test_client_media_endpoints_and_internal_control_endpoints_are_separate() -> None:
    services = load_compose()["services"]
    environment = services["backend"]["environment"]
    assert environment["MINDUEL_LIVEKIT_CONTROL_URL"] == "http://livekit:7880"
    assert environment["MINDUEL_LIVEKIT_SIGNALING_URL"] == "wss://livekit.minduel.local"
    assert environment["MINDUEL_TURN_INTERNAL_HOST"] == "coturn"
    assert "turn.minduel.local" in environment["MINDUEL_ICE_URLS"]
    assert "coturn" not in environment["MINDUEL_ICE_URLS"]
    assert "127.0.0.1:7880:7880" not in services["livekit"].get("ports", [])


def test_tls_edge_has_exact_stable_hosts_and_required_routes() -> None:
    services = load_compose()["services"]
    edge = services["reverse-proxy"]
    assert edge["ports"] == ["127.0.0.1:80:8080", "127.0.0.1:443:8443"]
    config = (ROOT / "infrastructure" / "reverse-proxy" / "nginx.conf").read_text(encoding="utf-8")
    for hostname in (
        "api.minduel.local",
        "admin.minduel.local",
        "livekit.minduel.local",
    ):
        assert f"server_name {hostname};" in config
    for route in ("location /ws", "location ^~ /v1/", "proxy_pass http://admin-web:8080;"):
        assert route in config
    assert "proxy_pass http://livekit:7880;" in config
    assert "ssl_certificate /etc/nginx/tls/tls.crt;" in config


def test_cors_is_exact_origin_only() -> None:
    origins = load_compose()["services"]["backend"]["environment"]["MINDUEL_CORS_ALLOWED_ORIGINS"]
    assert origins == "https://admin.minduel.local,http://localhost:4173,http://127.0.0.1:4173"
    assert "*" not in origins


def test_local_environment_is_generated_to_an_ignored_root_file() -> None:
    ignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
    generator = (ROOT / "scripts" / "create_local_env.py").read_text(encoding="utf-8")
    assert ".env.*" in ignore
    assert "!infrastructure/compose/.env.local.example" in ignore
    assert 'DESTINATION = ROOT / ".env.local"' in generator
    assert "SECRET_VARIABLES" in generator and "secrets.choice" in generator
    assert not (ROOT / "infrastructure" / "compose" / ".env.example").exists()


def test_example_environment_contains_synthetic_local_values_only() -> None:
    entries = {}
    for line in ENV_PATH.read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            key, value = line.split("=", 1)
            entries[key] = value
    assert entries
    assert set(entries) == {
        "POSTGRES_DB",
        "POSTGRES_USER",
        "POSTGRES_PASSWORD",
        "REDIS_PASSWORD",
        "LIVEKIT_API_KEY",
        "LIVEKIT_API_SECRET",
        "TURN_USERNAME",
        "TURN_PASSWORD",
        "BACKEND_SIGNING_KEY",
        "GRAFANA_ADMIN_USER",
        "GRAFANA_ADMIN_PASSWORD",
    }
    assert all("local" in value or value.startswith("synthetic-") for value in entries.values())
    assert all("prod" not in value.lower() for value in entries.values())


def test_only_kb_approved_postgres_extensions_are_enabled() -> None:
    sql = EXTENSIONS_PATH.read_text(encoding="utf-8")
    enabled = set(re.findall(r"CREATE\s+EXTENSION\s+IF\s+NOT\s+EXISTS\s+(\w+)", sql, re.I))
    assert enabled == {"vector", "pgcrypto"}
