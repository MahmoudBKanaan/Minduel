#!/usr/bin/env python3
"""Safe orchestration for the Minduel local-only Compose stack."""
from __future__ import annotations

import argparse
import base64
import ipaddress
import json
import socket
import ssl
import subprocess
import sys
import urllib.request
from pathlib import Path

from create_local_env import (
    BINARY_SECRET_VARIABLES,
    SECRET_VARIABLES,
    generate as generate_local_environment,
)


ROOT = Path(__file__).resolve().parents[1]
COMPOSE = ROOT / "infrastructure" / "compose" / "compose.yaml"
COMPOSE_PROFILES = {
    "emulator": ROOT / "infrastructure" / "compose" / "compose.emulator.yaml",
    "lan": ROOT / "infrastructure" / "compose" / "compose.lan.yaml",
}
ENVIRONMENT = ROOT / ".env.local"
PROJECT = "minduel-local"
REQUIRED_ENVIRONMENT = {
    "MINDUEL_NETWORK_PROFILE", "MINDUEL_LAN_IP",
    "POSTGRES_DB", "POSTGRES_USER", "POSTGRES_PASSWORD",
    "POSTGRES_MIGRATOR_PASSWORD", "POSTGRES_RUNTIME_PASSWORD", "REDIS_PASSWORD",
    "LIVEKIT_API_KEY", "LIVEKIT_API_SECRET", "TURN_USERNAME", "TURN_PASSWORD",
    "BACKEND_SIGNING_KEY", "REFRESH_HMAC_KEY", "IDENTITY_HMAC_KEY",
    "IDENTITY_ENCRYPTION_KEY", "LOCAL_PROVIDER_KEY",
    "GRAFANA_ADMIN_USER", "GRAFANA_ADMIN_PASSWORD",
}
BUILDABLE_SERVICES = [
    "backend", "admin-web", "livekit", "mail-capture", "otel-collector",
    "prometheus", "grafana", "loki",
]
EXTERNAL_IMAGE_SERVICES = ["postgres", "redis", "coturn", "reverse-proxy"]
FOUNDATION_SERVICES = [
    "postgres", "redis", "livekit", "coturn", "mail-capture", "loki", "otel-collector",
]
BACKEND_SERVICE = ["backend"]
APPLICATION_SERVICES = ["admin-web", "reverse-proxy", "prometheus", "grafana"]
ALL_SERVICES = set(FOUNDATION_SERVICES + BACKEND_SERVICE + APPLICATION_SERVICES)
REQUIRED_LOCAL_SEED = "001_synthetic_local_seed.sql"


def environment() -> dict[str, str]:
    if not ENVIRONMENT.is_file():
        raise RuntimeError(".env.local is missing; run python scripts/create_local_env.py")
    values: dict[str, str] = {}
    for number, raw in enumerate(ENVIRONMENT.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise RuntimeError(f".env.local:{number}: expected NAME=VALUE")
        name, value = line.split("=", 1)
        if name in values:
            raise RuntimeError(f".env.local:{number}: duplicate {name}")
        values[name] = value
    missing = sorted(name for name in REQUIRED_ENVIRONMENT if not values.get(name))
    unknown = sorted(set(values) - REQUIRED_ENVIRONMENT)
    if missing or unknown:
        raise RuntimeError(f"invalid .env.local; missing={missing}, unknown={unknown}")
    for name in SECRET_VARIABLES:
        value = values[name]
        if name in BINARY_SECRET_VARIABLES:
            try:
                decoded = base64.b64decode(value, validate=True)
            except ValueError as error:
                raise RuntimeError(f".env.local {name} must be base64 encoded") from error
            if len(decoded) < 32:
                raise RuntimeError(f".env.local {name} must contain at least 32 random bytes")
        elif not value.startswith("local-"):
            raise RuntimeError(f".env.local {name} must be a generated local-only value")
    profile = values["MINDUEL_NETWORK_PROFILE"]
    if profile not in COMPOSE_PROFILES:
        raise RuntimeError("MINDUEL_NETWORK_PROFILE must be 'emulator' or 'lan'")
    try:
        address = ipaddress.ip_address(values["MINDUEL_LAN_IP"])
    except ValueError as error:
        raise RuntimeError("MINDUEL_LAN_IP must be an IPv4 address") from error
    if profile == "lan" and (address.version != 4 or not address.is_private or address.is_loopback):
        raise RuntimeError("LAN profile requires a non-loopback private MINDUEL_LAN_IP")
    if profile == "emulator" and str(address) != "127.0.0.1":
        raise RuntimeError("emulator profile requires MINDUEL_LAN_IP=127.0.0.1")
    return values


def compose_command(profile: str, *arguments: str) -> list[str]:
    return [
        "docker", "compose", "-p", PROJECT, "--env-file", str(ENVIRONMENT),
        "-f", str(COMPOSE), "-f", str(COMPOSE_PROFILES[profile]),
        "--profile", profile, *arguments,
    ]


def compose(profile: str, *arguments: str, stdin: bytes | None = None) -> None:
    command = compose_command(profile, *arguments)
    subprocess.run(command, cwd=ROOT, input=stdin, check=True)


def compose_output(profile: str, *arguments: str) -> str:
    result = subprocess.run(
        compose_command(profile, *arguments), cwd=ROOT, text=True,
        capture_output=True, check=True,
    )
    return result.stdout


def preflight(values: dict[str, str]) -> None:
    """Fail closed before startup if configuration, bases, or local images are invalid."""
    profile = values["MINDUEL_NETWORK_PROFILE"]
    compose(profile, "config", "--quiet")
    compose(profile, "pull", "--policy", "missing", *EXTERNAL_IMAGE_SERVICES)
    compose(profile, "build", "--pull", *BUILDABLE_SERVICES)


def apply_sql(path: Path, values: dict[str, str]) -> None:
    compose(
        values["MINDUEL_NETWORK_PROFILE"],
        "exec", "-T", "postgres", "psql", "--set", "ON_ERROR_STOP=1",
        "--username", values["POSTGRES_USER"], "--dbname", values["POSTGRES_DB"],
        stdin=path.read_bytes(),
    )


def apply_sql_as_migrator(path: Path, values: dict[str, str]) -> None:
    compose(
        values["MINDUEL_NETWORK_PROFILE"],
        "exec", "-T", "postgres", "sh", "-ec",
        'PGPASSWORD="$POSTGRES_MIGRATOR_PASSWORD" exec psql --set ON_ERROR_STOP=1 '
        '--username minduel_migrator --dbname "$POSTGRES_DB"',
        stdin=path.read_bytes(),
    )


def health_checks(values: dict[str, str]) -> None:
    profile = values["MINDUEL_NETWORK_PROFILE"]
    records = json.loads(compose_output(profile, "ps", "--format", "json"))
    if isinstance(records, dict):
        records = [records]
    present = {record["Service"] for record in records}
    if present != ALL_SERVICES:
        raise RuntimeError(f"local service set mismatch; expected={sorted(ALL_SERVICES)}, actual={sorted(present)}")
    unhealthy = [
        record["Service"] for record in records
        if record.get("State") != "running" or record.get("Health") != "healthy"
    ]
    if unhealthy:
        raise RuntimeError(f"local services are not healthy: {sorted(unhealthy)}")
    context = ssl.create_default_context(cafile=ROOT / "build" / "local-tls" / "ca.crt")
    opener = urllib.request.build_opener(
        urllib.request.ProxyHandler({}), urllib.request.HTTPSHandler(context=context)
    )
    for url in (
        "https://api.minduel.local/actuator/health",
        "https://admin.minduel.local/",
    ):
        with opener.open(url, timeout=10) as response:
            if response.status >= 400:
                raise RuntimeError(f"unhealthy local endpoint: {url}")
    bind_ip = "127.0.0.1" if profile == "emulator" else values["MINDUEL_LAN_IP"]
    for port in (80, 443, 7880, 7881, 3478, 5349):
        with socket.create_connection((bind_ip, port), timeout=5):
            pass


def start(requested_profile: str | None = None, lan_ip: str | None = None) -> None:
    generate_local_environment(profile=requested_profile, lan_ip=lan_ip)
    values = environment()
    profile = values["MINDUEL_NETWORK_PROFILE"]
    if not (ROOT / "build" / "local-tls" / "tls.key").is_file():
        subprocess.run([sys.executable, str(ROOT / "scripts" / "create-local-tls.py")], check=True)
    preflight(values)
    compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *FOUNDATION_SERVICES)
    # Reconcile least-privilege role prerequisites and generated local passwords on every start,
    # including starts that reuse an existing PostgreSQL volume.
    apply_sql(ROOT / "infrastructure" / "postgres" / "init" / "002_roles.sql", values)
    apply_sql(ROOT / "infrastructure" / "postgres" / "init" / "003_local_login_roles.sql", values)
    # Spring Flyway is the sole migration authority and records ordered history before readiness.
    compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *BACKEND_SERVICE)
    apply_sql(ROOT / "infrastructure" / "postgres" / "roles.sql", values)
    seed_directory = ROOT / "infrastructure" / "postgres" / "seed"
    if not (seed_directory / REQUIRED_LOCAL_SEED).is_file():
        raise RuntimeError(f"required local seed is missing: {REQUIRED_LOCAL_SEED}")
    for seed_file in sorted(seed_directory.glob("[0-9][0-9][0-9]_*.sql")):
        apply_sql_as_migrator(seed_file, values)
    compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *APPLICATION_SERVICES)
    health_checks(values)


def stop() -> None:
    """Stop only the named local stack while retaining its durable volumes."""
    values = environment()
    compose(values["MINDUEL_NETWORK_PROFILE"], "down", "--remove-orphans")


def reset(confirmation: str | None) -> None:
    values = environment()
    expected = "RESET MINDUEL LOCAL"
    if confirmation is None and sys.stdin.isatty():
        confirmation = input(f"Type {expected!r} to delete only '{PROJECT}' volumes: ")
    if confirmation != expected:
        raise RuntimeError("local reset confirmation did not match; no volumes were deleted")
    compose(values["MINDUEL_NETWORK_PROFILE"], "down", "--volumes", "--remove-orphans")
    start()


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Authoritative lifecycle command for the Minduel local Compose stack."
    )
    subparsers = parser.add_subparsers(dest="command", required=True)
    start_parser = subparsers.add_parser("start", help="build, start, migrate, seed and health-check the stack")
    start_parser.add_argument("--profile", choices=tuple(COMPOSE_PROFILES), help="emulator or physical-device LAN networking")
    start_parser.add_argument("--lan-ip", help="private host IPv4 address required by the LAN profile")
    subparsers.add_parser("stop", help="stop the stack without deleting its volumes")
    subparsers.add_parser("validate", help="validate configuration, pull pinned external images and build every local image")
    reset_parser = subparsers.add_parser("reset", help="delete, recreate and reseed local volumes")
    reset_parser.add_argument("--confirm", help="required exact reset confirmation in non-interactive use")
    arguments = parser.parse_args(argv)

    try:
        if arguments.command == "start":
            start(arguments.profile, arguments.lan_ip)
        elif arguments.command == "stop":
            stop()
        elif arguments.command == "validate":
            preflight(environment())
        else:
            reset(arguments.confirm)
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
