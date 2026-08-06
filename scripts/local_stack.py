#!/usr/bin/env python3
"""Safe orchestration for the Minduel local-only Compose stack."""
from __future__ import annotations

import argparse
import socket
import ssl
import subprocess
import sys
import urllib.request
from pathlib import Path

from create_local_env import generate as generate_local_environment


ROOT = Path(__file__).resolve().parents[1]
COMPOSE = ROOT / "infrastructure" / "compose" / "compose.yaml"
ENVIRONMENT = ROOT / ".env.local"
PROJECT = "minduel-local"
REQUIRED_ENVIRONMENT = {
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
    if not all("local" in value.lower() or value.startswith("synthetic-") for value in values.values()):
        raise RuntimeError(".env.local must contain synthetic local-only values")
    return values


def compose(*arguments: str, stdin: bytes | None = None) -> None:
    command = [
        "docker", "compose", "-p", PROJECT, "--env-file", str(ENVIRONMENT),
        "-f", str(COMPOSE), *arguments,
    ]
    subprocess.run(command, cwd=ROOT, input=stdin, check=True)


def apply_sql(path: Path, values: dict[str, str]) -> None:
    compose(
        "exec", "-T", "postgres", "psql", "--set", "ON_ERROR_STOP=1",
        "--username", values["POSTGRES_USER"], "--dbname", values["POSTGRES_DB"],
        stdin=path.read_bytes(),
    )


def health_checks() -> None:
    compose("ps", "--status", "running")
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
    for port in (443, 5432, 6379, 3478, 9090, 3000):
        with socket.create_connection(("127.0.0.1", port), timeout=5):
            pass


def start() -> None:
    generate_local_environment()
    values = environment()
    if not (ROOT / "build" / "local-tls" / "tls.key").is_file():
        subprocess.run([sys.executable, str(ROOT / "scripts" / "create-local-tls.py")], check=True)
    compose("config", "--quiet")
    compose("build", "backend", "admin-web")
    compose("up", "-d", "--wait", *DEPENDENCIES)
    apply_sql(ROOT / "infrastructure" / "postgres" / "init" / "001_extensions.sql", values)
    for migration in sorted((ROOT / "backend").glob("*/src/main/resources/db/migration/*.sql")):
        apply_sql(migration, values)
    apply_sql(ROOT / "infrastructure" / "postgres" / "seed" / "001_synthetic_local_seed.sql", values)
    compose("up", "-d", "--wait", "backend", "admin-web", "reverse-proxy")
    health_checks()


def stop() -> None:
    """Stop only the named local stack while retaining its durable volumes."""
    environment()
    compose("down", "--remove-orphans")


def reset(confirmation: str | None) -> None:
    environment()
    expected = "RESET MINDUEL LOCAL"
    if confirmation is None and sys.stdin.isatty():
        confirmation = input(f"Type {expected!r} to delete only '{PROJECT}' volumes: ")
    if confirmation != expected:
        raise RuntimeError("local reset confirmation did not match; no volumes were deleted")
    compose("down", "--volumes", "--remove-orphans")
    start()


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Authoritative lifecycle command for the Minduel local Compose stack."
    )
    subparsers = parser.add_subparsers(dest="command", required=True)
    subparsers.add_parser("start", help="build, start, migrate, seed and health-check the stack")
    subparsers.add_parser("stop", help="stop the stack without deleting its volumes")
    reset_parser = subparsers.add_parser("reset", help="delete, recreate and reseed local volumes")
    reset_parser.add_argument("--confirm", help="required exact reset confirmation in non-interactive use")
    arguments = parser.parse_args(argv)

    try:
        if arguments.command == "start":
            start()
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
