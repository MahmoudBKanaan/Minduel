#!/usr/bin/env python3
"""Safe orchestration for the Minduel local-only Compose stack."""
from __future__ import annotations

import argparse
import ipaddress
import socket
import ssl
import subprocess
import sys
import urllib.request
from pathlib import Path

from create_local_env import generate as generate_local_environment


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
    "POSTGRES_DB", "POSTGRES_USER", "POSTGRES_PASSWORD", "REDIS_PASSWORD",
    "LIVEKIT_API_KEY", "LIVEKIT_API_SECRET", "TURN_USERNAME", "TURN_PASSWORD",
    "BACKEND_SIGNING_KEY", "GRAFANA_ADMIN_USER", "GRAFANA_ADMIN_PASSWORD",
}
DEPENDENCIES = [
    "postgres", "redis", "livekit", "coturn", "mail-capture", "otel-collector",
    "prometheus", "grafana", "loki",
]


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
    credential_values = [value for name, value in values.items() if name not in {
        "MINDUEL_NETWORK_PROFILE", "MINDUEL_LAN_IP",
    }]
    if not all("local" in value.lower() or value.startswith("synthetic-") for value in credential_values):
        raise RuntimeError(".env.local must contain synthetic local-only values")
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


def compose(profile: str, *arguments: str, stdin: bytes | None = None) -> None:
    command = [
        "docker", "compose", "-p", PROJECT, "--env-file", str(ENVIRONMENT),
        "-f", str(COMPOSE), "-f", str(COMPOSE_PROFILES[profile]),
        "--profile", profile, *arguments,
    ]
    subprocess.run(command, cwd=ROOT, input=stdin, check=True)


def apply_sql(path: Path, values: dict[str, str]) -> None:
    compose(
        values["MINDUEL_NETWORK_PROFILE"],
        "exec", "-T", "postgres", "psql", "--set", "ON_ERROR_STOP=1",
        "--username", values["POSTGRES_USER"], "--dbname", values["POSTGRES_DB"],
        stdin=path.read_bytes(),
    )


def health_checks(values: dict[str, str]) -> None:
    profile = values["MINDUEL_NETWORK_PROFILE"]
    compose(profile, "ps", "--status", "running")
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
    compose(profile, "config", "--quiet")
    compose(profile, "build", "backend", "admin-web")
    compose(profile, "up", "-d", "--wait", *DEPENDENCIES)
    apply_sql(ROOT / "infrastructure" / "postgres" / "init" / "001_extensions.sql", values)
    for migration in sorted((ROOT / "backend").glob("*/src/main/resources/db/migration/*.sql")):
        apply_sql(migration, values)
    apply_sql(ROOT / "infrastructure" / "postgres" / "seed" / "001_synthetic_local_seed.sql", values)
    compose(profile, "up", "-d", "--wait", "backend", "admin-web", "reverse-proxy")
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
    reset_parser = subparsers.add_parser("reset", help="delete, recreate and reseed local volumes")
    reset_parser.add_argument("--confirm", help="required exact reset confirmation in non-interactive use")
    arguments = parser.parse_args(argv)

    try:
        if arguments.command == "start":
            start(arguments.profile, arguments.lan_ip)
        elif arguments.command == "stop":
            stop()
        else:
            reset(arguments.confirm)
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
