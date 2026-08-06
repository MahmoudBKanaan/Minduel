from __future__ import annotations

import json
import os
from pathlib import Path
import re
import subprocess

import pytest
import yaml


ROOT = Path(__file__).resolve().parents[2]
COMPOSE_PATH = ROOT / "infrastructure" / "compose" / "compose.yaml"
ENV_PATH = ROOT / ".env.local"
COMPOSE_COMMAND = [
    "docker", "compose", "-p", "minduel-local", "--env-file", str(ENV_PATH),
    "-f", str(COMPOSE_PATH),
]
EXPECTED_SERVICES = {
    "postgres", "redis", "livekit", "coturn", "backend", "admin-web",
    "reverse-proxy", "mail-capture", "otel-collector", "prometheus", "grafana", "loki",
}


def compose(*arguments: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        [*COMPOSE_COMMAND, *arguments], cwd=ROOT, text=True, capture_output=True, check=check
    )


def require_running_stack() -> None:
    if os.environ.get("MINDUEL_RUN_LOCAL_STACK_TESTS") != "YES":
        pytest.skip("set MINDUEL_RUN_LOCAL_STACK_TESTS=YES to test a running local stack")
    if not ENV_PATH.is_file():
        pytest.fail(".env.local is required for local stack integration tests")


def test_private_ports_are_bound_only_to_loopback() -> None:
    services = yaml.safe_load(COMPOSE_PATH.read_text(encoding="utf-8"))["services"]
    for service in ("postgres", "redis", "prometheus", "grafana", "admin-web"):
        ports = services[service].get("ports", [])
        assert ports
        assert all(str(port).startswith("127.0.0.1:") for port in ports)


def test_admin_host_port_targets_nginx_and_backend_health_port_is_consistent() -> None:
    services = yaml.safe_load(COMPOSE_PATH.read_text(encoding="utf-8"))["services"]
    assert services["admin-web"]["ports"] == ["127.0.0.1:4173:8080"]
    assert services["backend"]["ports"] == ["127.0.0.1:8080:8080"]
    assert services["backend"]["environment"]["SERVER_PORT"] == "8080"
    assert "127.0.0.1:8080" in " ".join(services["backend"]["healthcheck"]["test"])


def test_livekit_and_turn_configuration_prohibit_recording_and_require_authentication() -> None:
    livekit = yaml.safe_load(
        (ROOT / "infrastructure" / "livekit" / "livekit.local.yaml").read_text(encoding="utf-8")
    )
    assert livekit["room"]["enabled_codecs"] == [{"mime": "audio/opus"}]
    assert "egress" not in livekit and "recording" not in livekit
    turn = (ROOT / "infrastructure" / "coturn" / "turnserver.local.conf").read_text(encoding="utf-8")
    assert "lt-cred-mech" in turn
    assert not re.search(r"(?m)^user=[^:]+:.+$", turn)
    turn_command = yaml.safe_load(COMPOSE_PATH.read_text(encoding="utf-8"))["services"]["coturn"]["command"]
    assert any(value.startswith("--user=${TURN_USERNAME:") for value in turn_command)
    assert "tls-listening-port=5349" in turn


def test_running_services_are_healthy() -> None:
    require_running_stack()
    result = compose("ps", "--format", "json")
    records = json.loads(result.stdout)
    if isinstance(records, dict):
        records = [records]
    assert {record["Service"] for record in records} == EXPECTED_SERVICES
    assert all(record["State"] == "running" for record in records)
    assert all(record.get("Health", "healthy") == "healthy" for record in records)


def test_pgvector_extension_is_available() -> None:
    require_running_stack()
    result = compose(
        "exec", "-T", "postgres", "psql", "--username", "minduel_local",
        "--dbname", "minduel_local", "--tuples-only", "--command",
        "SELECT extversion FROM pg_extension WHERE extname = 'vector';",
    )
    assert result.stdout.strip()


def test_redis_rejects_unauthenticated_and_accepts_authenticated_clients() -> None:
    require_running_stack()
    rejected = compose("exec", "-T", "redis", "redis-cli", "PING", check=False)
    assert rejected.returncode != 0 or "NOAUTH" in rejected.stdout + rejected.stderr
    accepted = compose(
        "exec", "-T", "redis", "redis-cli", "-a",
        "synthetic-local-redis-password", "PING",
    )
    assert "PONG" in accepted.stdout
