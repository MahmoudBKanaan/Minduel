from pathlib import Path
import re

import yaml


ROOT = Path(__file__).resolve().parents[2]
COMPOSE_PATH = ROOT / "infrastructure" / "compose" / "compose.yaml"
EMULATOR_COMPOSE_PATH = ROOT / "infrastructure" / "compose" / "compose.emulator.yaml"
LAN_COMPOSE_PATH = ROOT / "infrastructure" / "compose" / "compose.lan.yaml"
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


def load_overlay(path: Path) -> dict:
    return yaml.safe_load(path.read_text(encoding="utf-8"))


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
    assert services["backend"]["depends_on"]["redis"]["condition"] == "service_healthy"
    assert services["backend"]["depends_on"]["livekit"]["condition"] == "service_healthy"
    assert services["backend"]["depends_on"]["coturn"]["condition"] == "service_healthy"
    assert services["backend"]["depends_on"]["otel-collector"]["condition"] == "service_healthy"
    assert compose["networks"]["data"]["internal"] is True
    assert compose["networks"]["observability"]["internal"] is True
    assert "host-access" not in compose["networks"]
    for name in (
        "postgres", "redis", "backend", "admin-web", "mail-capture", "otel-collector",
        "prometheus", "grafana", "loki",
    ):
        assert not services[name].get("ports"), f"{name} must not publish a host port"
    for name in ("livekit", "coturn", "reverse-proxy"):
        assert services[name]["profiles"] == ["emulator", "lan"]
        assert not services[name].get("ports"), f"{name} ports belong only in network overlays"


def test_every_service_has_bounded_restart_health_and_resource_limits() -> None:
    services = load_compose()["services"]
    for name, service in services.items():
        assert service["restart"] == "on-failure:5", f"{name} must not hide an endless crash loop"
        assert service["healthcheck"], f"{name} has no health contract"
        assert float(service["cpus"]) > 0
        assert service["mem_limit"]
        assert int(service["pids_limit"]) > 0
        nofile = service["ulimits"]["nofile"]
        assert int(nofile["soft"]) <= int(nofile["hard"])


def test_health_dependencies_wait_for_consumed_services() -> None:
    services = load_compose()["services"]
    required = {
        "backend": {"postgres", "redis", "livekit", "coturn", "otel-collector"},
        "admin-web": {"backend"},
        "reverse-proxy": {"backend", "admin-web", "livekit"},
        "otel-collector": {"loki", "postgres", "redis"},
        "prometheus": {"backend", "otel-collector"},
        "grafana": {"prometheus", "loki"},
    }
    for consumer, dependencies in required.items():
        declared = services[consumer]["depends_on"]
        assert dependencies <= set(declared)
        assert all(declared[name]["condition"] == "service_healthy" for name in dependencies)


def test_durable_local_state_uses_named_volumes() -> None:
    compose = load_compose()
    volumes = compose["volumes"]
    assert {"postgres-data", "prometheus-data", "grafana-data", "loki-data"} <= set(volumes)
    assert "postgres-data:/var/lib/postgresql" in compose["services"]["postgres"]["volumes"]
    assert "grafana-data:/var/lib/grafana" in compose["services"]["grafana"]["volumes"]
    redis_config = (ROOT / "infrastructure" / "redis" / "redis.conf").read_text(encoding="utf-8")
    assert "appendonly no" in redis_config
    assert not any(str(volume).startswith("redis-data:") for volume in compose["services"]["redis"]["volumes"])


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
    assert 'compose(profile, "build", "--pull", *BUILDABLE_SERVICES)' in lifecycle
    assert 'compose(profile, "config", "--quiet")' in lifecycle
    assert 'compose(profile, "pull", "--policy", "missing", *EXTERNAL_IMAGE_SERVICES)' in lifecycle


def test_backend_database_and_redis_use_real_spring_runtime_bindings() -> None:
    environment = load_compose()["services"]["backend"]["environment"]
    assert environment["SPRING_DATASOURCE_URL"].startswith("jdbc:postgresql://postgres:5432/")
    assert environment["SPRING_DATASOURCE_USERNAME"] == "minduel_app"
    assert environment["SPRING_DATASOURCE_PASSWORD"] == "${POSTGRES_RUNTIME_PASSWORD:?Generate .env.local from .env.local.example}"
    assert environment["SPRING_FLYWAY_USER"] == "minduel_migrator"
    assert environment["SPRING_FLYWAY_PASSWORD"] == "${POSTGRES_MIGRATOR_PASSWORD:?Generate .env.local from .env.local.example}"
    assert environment["MINDUEL_DATABASE_USERNAME"] == "minduel_app"
    assert environment["MINDUEL_DATABASE_PASSWORD"] == "${POSTGRES_RUNTIME_PASSWORD:?Generate .env.local from .env.local.example}"
    assert environment["SPRING_FLYWAY_PASSWORD"] != environment["SPRING_DATASOURCE_PASSWORD"]
    assert environment["SPRING_FLYWAY_ENABLED"] == "true"
    assert environment["SPRING_FLYWAY_LOCATIONS"] == "classpath:db/migration"
    assert environment["SPRING_FLYWAY_VALIDATE_ON_MIGRATE"] == "true"
    assert environment["SPRING_FLYWAY_OUT_OF_ORDER"] == "false"
    assert environment["SPRING_FLYWAY_CLEAN_DISABLED"] == "true"
    assert environment["SPRING_JPA_GENERATE_DDL"] == "false"
    assert environment["SPRING_JPA_HIBERNATE_DDL_AUTO"] == "validate"
    assert environment["SPRING_DATA_REDIS_HOST"] == "redis"
    assert str(environment["SPRING_DATA_REDIS_PORT"]) == "6379"
    assert environment["SPRING_DATA_REDIS_PASSWORD"] == "${REDIS_PASSWORD:?Generate .env.local from .env.local.example}"
    assert str(environment["SPRING_DATA_REDIS_SSL_ENABLED"]).lower() == "false"
    assert str(environment["SPRING_DATA_REDIS_DATABASE"]) == "0"


def test_postgres_prerequisites_run_before_the_single_backend_migrator() -> None:
    compose = load_compose()
    postgres_volumes = compose["services"]["postgres"]["volumes"]
    assert "../postgres/init:/docker-entrypoint-initdb.d:ro" in postgres_volumes
    init_files = sorted(path.name for path in (ROOT / "infrastructure" / "postgres" / "init").glob("*.sql"))
    assert init_files[:2] == ["001_extensions.sql", "002_roles.sql"]
    extensions = EXTENSIONS_PATH.read_text(encoding="utf-8")
    assert "CREATE EXTENSION IF NOT EXISTS vector" in extensions
    assert "CREATE EXTENSION IF NOT EXISTS pgcrypto" in extensions
    assert not any(name == "migrator" for name in compose["services"])


def test_backend_health_and_proxy_use_private_container_port_9000() -> None:
    services = load_compose()["services"]
    assert services["backend"]["environment"]["SERVER_PORT"] == "9000"
    assert "ports" not in services["backend"]
    backend_probe = " ".join(services["backend"]["healthcheck"]["test"])
    assert "127.0.0.1:9000/actuator/health/liveness" in backend_probe
    assert "127.0.0.1:9000/actuator/health/readiness" in backend_probe
    assert "ports" not in services["admin-web"]
    assert services["admin-web"]["depends_on"]["backend"]["condition"] == "service_healthy"
    nginx = (ROOT / "admin-web" / "container" / "nginx.conf").read_text(encoding="utf-8")
    assert "listen 8080;" in nginx
    assert "location /admin-api/" in nginx
    assert "proxy_pass http://backend:9000;" in nginx
    edge = (ROOT / "infrastructure" / "reverse-proxy" / "nginx.conf").read_text(encoding="utf-8")
    assert "server_name api.minduel.local;" in edge
    assert "location ^~ /v1/" in edge
    assert "proxy_pass http://backend:9000;" in edge


def test_client_media_endpoints_and_internal_control_endpoints_are_separate() -> None:
    services = load_compose()["services"]
    environment = services["backend"]["environment"]
    assert environment["MINDUEL_LIVEKIT_CONTROL_URL"] == "http://livekit:7880"
    assert environment["MINDUEL_LIVEKIT_SIGNALING_URL"] == "wss://livekit.minduel.local"
    assert environment["MINDUEL_TURN_INTERNAL_HOST"] == "coturn"
    assert "turn.minduel.local" in environment["MINDUEL_ICE_URLS"]
    assert "coturn" not in environment["MINDUEL_ICE_URLS"]
    emulator = load_overlay(EMULATOR_COMPOSE_PATH)["services"]
    lan = load_overlay(LAN_COMPOSE_PATH)["services"]
    assert "--node-ip" in emulator["livekit"]["command"]
    assert "10.0.2.2" in emulator["livekit"]["command"]
    assert any("MINDUEL_LAN_IP" in value for value in lan["livekit"]["command"])


def test_tls_edge_has_exact_stable_hosts_and_required_routes() -> None:
    services = load_compose()["services"]
    edge = services["reverse-proxy"]
    assert "ports" not in edge
    emulator_ports = load_overlay(EMULATOR_COMPOSE_PATH)["services"]["reverse-proxy"]["ports"]
    lan_ports = load_overlay(LAN_COMPOSE_PATH)["services"]["reverse-proxy"]["ports"]
    assert emulator_ports == ["127.0.0.1:80:8080/tcp", "127.0.0.1:443:8443/tcp"]
    assert all(value.startswith("${MINDUEL_LAN_IP:") for value in lan_ports)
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
    assert origins == "https://admin.minduel.local,http://localhost:9001,http://127.0.0.1:9001"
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
        "MINDUEL_NETWORK_PROFILE",
        "MINDUEL_LAN_IP",
        "MINDUEL_LIVE_AUDIO_ENABLED",
        "POSTGRES_DB",
        "POSTGRES_USER",
        "POSTGRES_PASSWORD",
        "POSTGRES_MIGRATOR_PASSWORD",
        "POSTGRES_RUNTIME_PASSWORD",
        "REDIS_PASSWORD",
        "LIVEKIT_API_KEY",
        "LIVEKIT_API_SECRET",
        "TURN_USERNAME",
        "TURN_PASSWORD",
        "BACKEND_SIGNING_KEY",
        "REFRESH_HMAC_KEY",
        "IDENTITY_HMAC_KEY",
        "IDENTITY_ENCRYPTION_KEY",
        "LOCAL_PROVIDER_KEY",
        "ADMIN_LOCAL_PROVIDER_KEY",
        "GRAFANA_ADMIN_USER",
        "GRAFANA_ADMIN_PASSWORD",
    }
    assert entries["MINDUEL_NETWORK_PROFILE"] == "emulator"
    assert entries["MINDUEL_LAN_IP"] == "127.0.0.1"
    credential_entries = {
        name: value for name, value in entries.items()
        if name not in {"MINDUEL_NETWORK_PROFILE", "MINDUEL_LAN_IP", "MINDUEL_LIVE_AUDIO_ENABLED"}
    }
    binary_keys = {
        "REFRESH_HMAC_KEY", "IDENTITY_HMAC_KEY", "IDENTITY_ENCRYPTION_KEY", "LOCAL_PROVIDER_KEY",
        "ADMIN_LOCAL_PROVIDER_KEY",
    }
    assert all(
        "local" in value or value.startswith("synthetic-")
        for name, value in credential_entries.items()
        if name not in binary_keys
    )
    decoded_keys = {name: __import__("base64").b64decode(entries[name], validate=True) for name in binary_keys}
    assert all(len(value) >= 32 for value in decoded_keys.values())
    assert len(decoded_keys["IDENTITY_ENCRYPTION_KEY"]) == 32
    assert all("prod" not in value.lower() for value in entries.values())


def test_network_overlays_publish_only_fixed_media_and_edge_ports() -> None:
    expected_container_ports = {
        "mail-capture": {"8025:8025/tcp"},
        "livekit": {"7880:7880/tcp", "7881:7881/tcp", "7882:7882/udp"},
        "coturn": {
            "3478:3478/tcp", "3478:3478/udp", "5349:5349/tcp",
            "49160-49200:49160-49200/udp",
        },
        "reverse-proxy": {"80:8080/tcp", "443:8443/tcp"},
    }
    for path, prefix in ((EMULATOR_COMPOSE_PATH, "127.0.0.1:"), (LAN_COMPOSE_PATH, "${MINDUEL_LAN_IP:")):
        services = load_overlay(path)["services"]
        assert set(services) == set(expected_container_ports)
        for name, expected in expected_container_ports.items():
            ports = services[name]["ports"]
            service_prefix = "127.0.0.1:" if name == "mail-capture" else prefix
            assert all(value.startswith(service_prefix) for value in ports)
            assert {
                value.split(":", 1)[1]
                if service_prefix == "127.0.0.1:"
                else value.rsplit("}", 1)[1].lstrip(":")
                for value in ports
            } == expected


def test_coturn_private_peer_exceptions_are_exact_and_profile_scoped() -> None:
    config = (ROOT / "infrastructure" / "coturn" / "turnserver.local.conf").read_text(encoding="utf-8")
    assert "allowed-peer-ip=172.31.50.10" in config
    assert "allowed-peer-ip=172.31.50.11" in config
    assert "listening-ip=172.31.50.11" in config
    assert "relay-ip=172.31.50.11" in config
    assert "denied-peer-ip=10.0.0.0-10.255.255.255" in config
    assert "denied-peer-ip=172.16.0.0-172.31.255.255" in config
    assert "denied-peer-ip=192.168.0.0-192.168.255.255" in config
    emulator_command = load_overlay(EMULATOR_COMPOSE_PATH)["services"]["coturn"]["command"]
    lan_command = load_overlay(LAN_COMPOSE_PATH)["services"]["coturn"]["command"]
    assert "--allowed-peer-ip=10.0.2.2" in emulator_command
    assert any(value.startswith("--allowed-peer-ip=${MINDUEL_LAN_IP:") for value in lan_command)
    assert not any("0.0.0.0-255.255.255.255" in value for value in emulator_command + lan_command)
    health = load_compose()["services"]["coturn"]["healthcheck"]["test"]
    assert "/health/coturn-healthcheck.sh" in health
    health_script = (ROOT / "infrastructure" / "coturn" / "healthcheck.sh").read_text(encoding="utf-8")
    assert "turnutils_uclient" in health_script
    assert "turnutils_stunclient" in health_script
    assert "minduel-turn-allocation-ready" in health_script
    assert "172.31.50.11" in health_script


def test_observability_and_media_health_probes_target_real_readiness_endpoints() -> None:
    services = load_compose()["services"]
    expected = {
        "livekit": "127.0.0.1:7880/",
        "mail-capture": "127.0.0.1:8025/readyz",
        "otel-collector": "127.0.0.1:13133/",
        "prometheus": "127.0.0.1:9090/-/ready",
        "grafana": "127.0.0.1:3000/api/health",
        "loki": "127.0.0.1:3100/ready",
    }
    for name, endpoint in expected.items():
        assert endpoint in " ".join(services[name]["healthcheck"]["test"])
    otel = yaml.safe_load((ROOT / "infrastructure" / "otel" / "otel-collector.yaml").read_text(encoding="utf-8"))
    assert otel["extensions"]["health_check"]["endpoint"] == "0.0.0.0:13133"
    assert "health_check" in otel["service"]["extensions"]


def test_only_kb_approved_postgres_extensions_are_enabled() -> None:
    sql = EXTENSIONS_PATH.read_text(encoding="utf-8")
    enabled = set(re.findall(r"CREATE\s+EXTENSION\s+IF\s+NOT\s+EXISTS\s+(\w+)", sql, re.I))
    assert enabled == {"vector", "pgcrypto"}
