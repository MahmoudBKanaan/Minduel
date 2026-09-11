#!/usr/bin/env python3
"""Safe orchestration for the Minduel local-only Compose stack."""
from __future__ import annotations

import argparse
import base64
from datetime import datetime, timezone
import hashlib
import hmac
import ipaddress
import json
import re
import socket
import ssl
import subprocess
import sys
import time
import urllib.error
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
ADMIN_DEV_COMPOSE = ROOT / "infrastructure" / "compose" / "compose.admin-dev.yaml"
ADMIN_DEV_MARKER = ROOT / "build" / "local-admin-web-dev.enabled"
LEAN_COMPOSE = ROOT / "infrastructure" / "compose" / "compose.lean.yaml"
OBSERVABILITY_COMPOSE = ROOT / "infrastructure" / "compose" / "compose.observability.yaml"
STACK_MODE_MARKER = ROOT / "build" / "local-stack-mode"
STACK_MODES = ("lean", "full")
PROJECT = "minduel-local"
REQUIRED_ENVIRONMENT = {
    "MINDUEL_NETWORK_PROFILE", "MINDUEL_LAN_IP", "MINDUEL_LIVE_AUDIO_ENABLED",
    "POSTGRES_DB", "POSTGRES_USER", "POSTGRES_PASSWORD",
    "POSTGRES_MIGRATOR_PASSWORD", "POSTGRES_RUNTIME_PASSWORD", "REDIS_PASSWORD",
    "LIVEKIT_API_KEY", "LIVEKIT_API_SECRET", "TURN_USERNAME", "TURN_PASSWORD",
    "BACKEND_SIGNING_KEY", "REFRESH_HMAC_KEY", "IDENTITY_HMAC_KEY",
    "IDENTITY_ENCRYPTION_KEY", "LOCAL_PROVIDER_KEY", "ADMIN_LOCAL_PROVIDER_KEY",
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
LEAN_SERVICES = ALL_SERVICES - {"loki", "otel-collector", "prometheus", "grafana"}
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


def current_stack_mode() -> str:
    if STACK_MODE_MARKER.is_file():
        stored = STACK_MODE_MARKER.read_text(encoding="utf-8").strip()
        if stored in STACK_MODES:
            return stored
    return "lean"


def services_for_mode(mode: str | None = None) -> set[str]:
    return LEAN_SERVICES if (mode or current_stack_mode()) == "lean" else ALL_SERVICES


def compose_command(
    profile: str, *arguments: str, admin_dev: bool | None = None, stack_mode: str | None = None
) -> list[str]:
    development = False if admin_dev is None else admin_dev
    mode = stack_mode or current_stack_mode()
    return [
        "docker", "compose", "-p", PROJECT, "--env-file", str(ENVIRONMENT),
        "-f", str(COMPOSE), "-f", str(COMPOSE_PROFILES[profile]),
        *(["-f", str(LEAN_COMPOSE)] if mode == "lean" else []),
        *(["-f", str(OBSERVABILITY_COMPOSE)] if mode == "full" else []),
        *(["-f", str(ADMIN_DEV_COMPOSE)] if development else []),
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


def compose_result(profile: str, *arguments: str) -> subprocess.CompletedProcess[str]:
    """Run a diagnostic Compose command without aborting the rest of a status report."""
    return subprocess.run(
        compose_command(profile, *arguments), cwd=ROOT, text=True,
        capture_output=True, check=False,
    )


def diagnostic_scalar(profile: str, values: dict[str, str], sql: str) -> str | None:
    result = compose_result(
        profile, "exec", "-T", "postgres", "psql", "--no-psqlrc", "--tuples-only",
        "--no-align", "--set", "ON_ERROR_STOP=1", "--username", values["POSTGRES_USER"],
        "--dbname", values["POSTGRES_DB"], "--command", sql,
    )
    return result.stdout.strip() if result.returncode == 0 else None


def parse_compose_records(output: str) -> list[dict[str, object]]:
    if not output.strip():
        return []
    try:
        parsed = json.loads(output)
        return [parsed] if isinstance(parsed, dict) else parsed
    except json.JSONDecodeError:
        # Compose v2 emits one JSON object per line when more than one service is present.
        return [json.loads(line) for line in output.splitlines() if line.strip()]


def livekit_room_count(values: dict[str, str]) -> int | None:
    """Query the local Room Service without printing or persisting its short-lived credential."""
    now = int(time.time())
    header = {"alg": "HS256", "typ": "JWT"}
    claims = {
        "iss": values["LIVEKIT_API_KEY"], "nbf": now - 5, "exp": now + 60,
        "video": {"roomList": True},
    }

    def segment(payload: dict[str, object]) -> str:
        encoded = json.dumps(payload, separators=(",", ":")).encode("utf-8")
        return base64.urlsafe_b64encode(encoded).rstrip(b"=").decode("ascii")

    unsigned = f"{segment(header)}.{segment(claims)}"
    signature = hmac.new(
        values["LIVEKIT_API_SECRET"].encode("utf-8"), unsigned.encode("ascii"), hashlib.sha256
    ).digest()
    token = unsigned + "." + base64.urlsafe_b64encode(signature).rstrip(b"=").decode("ascii")
    bind_ip = "127.0.0.1" if values["MINDUEL_NETWORK_PROFILE"] == "emulator" else values["MINDUEL_LAN_IP"]
    request = urllib.request.Request(
        f"http://{bind_ip}:7880/twirp/livekit.RoomService/ListRooms",
        data=b"{}",
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=3) as response:
            payload = json.loads(response.read().decode("utf-8"))
        return len(payload.get("rooms") or [])
    except (OSError, ValueError, urllib.error.URLError):
        return None


def local_status(values: dict[str, str]) -> dict[str, object]:
    profile = values["MINDUEL_NETWORK_PROFILE"]
    stack_mode = current_stack_mode()
    bind_ip = "127.0.0.1" if profile == "emulator" else values["MINDUEL_LAN_IP"]
    report: dict[str, object] = {
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "profile": profile,
        "stackMode": stack_mode,
        "endpoints": {
            "participantApi": "https://api.minduel.local/v1",
            "participantWebSocket": "wss://api.minduel.local/ws/battles",
            "adminSpa": "https://admin.minduel.local/",
            "liveKit": "wss://livekit.minduel.local/",
            "mailCapture": "http://127.0.0.1:8025/",
            "grafana": "https://grafana.minduel.local/",
            "turn": f"turn:{bind_ip}:3478 and turns:{bind_ip}:5349",
        },
        "localCredentials": {
            "participantProvider": "subjects below; assertion key is LOCAL_PROVIDER_KEY in ignored .env.local",
            "adminProvider": "subjects below; assertion key is ADMIN_LOCAL_PROVIDER_KEY in ignored .env.local",
            "grafanaUsername": values["GRAFANA_ADMIN_USER"],
            "grafanaPassword": "GRAFANA_ADMIN_PASSWORD in ignored .env.local (never printed)",
        },
        "testIdentities": {
            "participants": ["local-participant-1", "local-participant-2"],
            "administrators": {
                "CONTENT_EDITOR": "local-content-editor",
                "CONTENT_REVIEWER": "local-content-reviewer",
                "MODERATOR": "local-moderator",
                "TRUST_SAFETY_LEAD": "local-trust-safety-lead",
                "PRIVACY_OPERATOR": "local-privacy-operator",
                "SUPPORT_AGENT": "local-support-agent",
                "SYSTEM_ADMINISTRATOR": "local-system-administrator",
                "SECURITY_AUDITOR": "local-security-auditor",
            },
        },
    }
    ps = compose_result(profile, "ps", "--format", "json")
    records: list[dict[str, object]] = []
    if ps.returncode == 0 and ps.stdout.strip():
        records = parse_compose_records(ps.stdout)
    containers = {
        str(record.get("Service")): {
            "state": record.get("State", "unknown"),
            "health": record.get("Health") or "none",
        }
        for record in records
    }
    report["containers"] = containers
    report["healthyContainers"] = sum(
        1 for value in containers.values()
        if value["state"] == "running" and value["health"] == "healthy"
    )
    report["expectedContainers"] = len(services_for_mode(stack_mode))

    readiness: str | None = None
    ca = ROOT / "build" / "local-tls" / "ca.crt"
    if ca.is_file():
        try:
            context = ssl.create_default_context(cafile=ca)
            opener = urllib.request.build_opener(
                urllib.request.ProxyHandler({}), urllib.request.HTTPSHandler(context=context)
            )
            with opener.open("https://api.minduel.local/actuator/health/readiness", timeout=3) as response:
                readiness = json.loads(response.read().decode("utf-8")).get("status")
        except (OSError, ValueError, urllib.error.URLError):
            readiness = "UNREACHABLE"
    report["backendReadiness"] = readiness or "UNKNOWN"

    report["schemaVersion"] = diagnostic_scalar(
        profile, values,
        "SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1",
    )
    report["seededContentVersion"] = diagnostic_scalar(
        profile, values, "SELECT min(seed_version) FROM minduel.local_seed_manifest"
    )
    report["activeBattles"] = _integer_or_none(diagnostic_scalar(
        profile, values,
        "SELECT count(*) FROM minduel.battle WHERE state IN ('LOBBY','ACTIVE','SCORING')",
    ))

    redis = compose_result(
        profile, "exec", "-T", "redis", "redis-cli", "-a", values["REDIS_PASSWORD"],
        "--no-auth-warning", "--scan", "--pattern", "minduel:ws:session:*",
    )
    report["activeWebSockets"] = (
        len([line for line in redis.stdout.splitlines() if line.strip()])
        if redis.returncode == 0 else None
    )
    report["liveKitRooms"] = livekit_room_count(values)

    logs = compose_result(profile, "logs", "--since", "10m", "--no-color")
    error_counts: dict[str, int] = {}
    if logs.returncode == 0:
        for line in logs.stdout.splitlines():
            if not re.search(r'(?i)("severity"\s*:\s*"ERROR"|\bERROR\b|\bException\b)', line):
                continue
            prefix = line.split("|", 1)[0].strip()
            match = re.match(r"^minduel-local-(.+)-\d+$", prefix)
            service = match.group(1) if match else (prefix or "unknown")
            error_counts[service] = error_counts.get(service, 0) + 1
    report["recentErrors10m"] = {
        "total": sum(error_counts.values()), "byService": error_counts,
    }
    return report


def _integer_or_none(value: str | None) -> int | None:
    try:
        return int(value) if value is not None and value != "" else None
    except ValueError:
        return None


def print_status(report: dict[str, object]) -> None:
    containers = report["containers"]
    print(f"Minduel local status ({report['profile']}, {report['stackMode']})")
    print(f"Containers: {report['healthyContainers']}/{report['expectedContainers']} healthy")
    for service, value in sorted(containers.items()):
        print(f"  {service:<18} {value['state']:<10} {value['health']}")
    print(f"Backend readiness:      {report['backendReadiness']}")
    print(f"Schema version:         {report['schemaVersion'] or 'unavailable'}")
    print(f"Seeded content version: {report['seededContentVersion'] or 'unavailable'}")
    print(f"Active WebSockets:      {_display(report['activeWebSockets'])}")
    print(f"Active battles:         {_display(report['activeBattles'])}")
    print(f"LiveKit rooms:          {_display(report['liveKitRooms'])}")
    errors = report["recentErrors10m"]
    print(f"Recent errors (10m):    {errors['total']} {errors['byService']}")
    print("Endpoints:")
    for name, url in report["endpoints"].items():
        print(f"  {name:<24} {url}")
    print("Local credentials (secret values are never printed):")
    for name, value in report["localCredentials"].items():
        print(f"  {name:<24} {value}")
    print("Participant test subjects: " + ", ".join(report["testIdentities"]["participants"]))
    print("Administrator test subjects:")
    for role, subject in report["testIdentities"]["administrators"].items():
        print(f"  {role:<24} {subject}")


def _display(value: object) -> object:
    return "unavailable" if value is None else value


def preflight(values: dict[str, str], build_missing: bool = False) -> None:
    """Fail closed before startup if configuration, bases, or local images are invalid."""
    profile = values["MINDUEL_NETWORK_PROFILE"]
    compose(profile, "config", "--quiet")
    mode = current_stack_mode()
    active = services_for_mode(mode)
    buildable = [service for service in BUILDABLE_SERVICES if service in active]
    external = [service for service in EXTERNAL_IMAGE_SERVICES if service in active]
    compose(profile, "pull", "--policy", "missing", *external)
    if not build_missing:
        compose(profile, "build", "--pull", *buildable)
        return
    # A daily launch can reuse installed service images; explicit builds still
    # use the full preflight above. Never print rendered configuration/secrets.
    configuration = json.loads(compose_output(profile, "config", "--format", "json"))
    missing = []
    for service in buildable:
        image = configuration["services"][service]["image"]
        probe = subprocess.run(
            ["docker", "image", "inspect", image], cwd=ROOT,
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=30,
        )
        if probe.returncode != 0:
            missing.append(service)
    if missing:
        compose(profile, "build", *missing)
    else:
        print("All local service images already exist; reusing them.", flush=True)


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
    records = parse_compose_records(compose_output(profile, "ps", "--format", "json"))
    present = {record["Service"] for record in records}
    expected = services_for_mode()
    if present != expected:
        raise RuntimeError(f"local service set mismatch; expected={sorted(expected)}, actual={sorted(present)}")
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
    urls = ["https://api.minduel.local/actuator/health", "https://admin.minduel.local/"]
    if current_stack_mode() == "full":
        urls.append("https://grafana.minduel.local/api/health")
    for url in urls:
        with opener.open(url, timeout=10) as response:
            if response.status >= 400:
                raise RuntimeError(f"unhealthy local endpoint: {url}")
    bind_ip = "127.0.0.1" if profile == "emulator" else values["MINDUEL_LAN_IP"]
    for port in (80, 443, 7880, 7881, 3478, 5349):
        with socket.create_connection((bind_ip, port), timeout=5):
            pass


def start(
    requested_profile: str | None = None,
    lan_ip: str | None = None,
    build_missing: bool = False,
    stack_mode: str = "lean",
) -> None:
    if stack_mode not in STACK_MODES:
        raise RuntimeError(f"unsupported stack mode: {stack_mode}")
    STACK_MODE_MARKER.parent.mkdir(parents=True, exist_ok=True)
    STACK_MODE_MARKER.write_text(stack_mode + "\n", encoding="utf-8")
    generate_local_environment(profile=requested_profile, lan_ip=lan_ip)
    values = environment()
    profile = values["MINDUEL_NETWORK_PROFILE"]
    if stack_mode == "lean":
        subprocess.run(
            compose_command(
                profile,
                "stop",
                "loki",
                "otel-collector",
                "prometheus",
                "grafana",
                stack_mode="full",
            ),
            cwd=ROOT,
            check=False,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
    if not (ROOT / "build" / "local-tls" / "tls.key").is_file():
        subprocess.run([sys.executable, str(ROOT / "scripts" / "create-local-tls.py")], check=True)
    preflight(values, build_missing=build_missing)
    foundation = [service for service in FOUNDATION_SERVICES if service in services_for_mode(stack_mode)]
    application = [service for service in APPLICATION_SERVICES if service in services_for_mode(stack_mode)]
    compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *foundation)
    # Reconcile least-privilege role prerequisites and generated local passwords on every start,
    # including starts that reuse an existing PostgreSQL volume.
    apply_sql(ROOT / "infrastructure" / "postgres" / "init" / "002_roles.sql", values)
    apply_sql(ROOT / "infrastructure" / "postgres" / "init" / "003_local_login_roles.sql", values)
    # Reconcile grants for tables already present in a reused volume before the application can
    # execute ready-event listeners or scheduled jobs. The same idempotent grant set is applied
    # again after Flyway so newly migrated tables are covered too.
    apply_sql(ROOT / "infrastructure" / "postgres" / "roles.sql", values)
    # Spring Flyway is the sole migration authority and records ordered history before readiness.
    compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *BACKEND_SERVICE)
    apply_sql(ROOT / "infrastructure" / "postgres" / "roles.sql", values)
    seed_directory = ROOT / "infrastructure" / "postgres" / "seed"
    if not (seed_directory / REQUIRED_LOCAL_SEED).is_file():
        raise RuntimeError(f"required local seed is missing: {REQUIRED_LOCAL_SEED}")
    for seed_file in sorted(seed_directory.glob("[0-9][0-9][0-9]_*.sql")):
        apply_sql_as_migrator(seed_file, values)
    compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *application)
    health_checks(values)


def admin_development(disable: bool = False) -> None:
    """Switch only the admin service; remember the mode for subsequent stack starts."""
    profile = environment()["MINDUEL_NETWORK_PROFILE"]
    development = not disable
    if development:
        subprocess.run(
            compose_command(profile, "build", "admin-web", admin_dev=True), cwd=ROOT, check=True,
        )
    subprocess.run(
        compose_command(
            profile, "up", "-d", "--no-deps", "--wait", "--wait-timeout", "120",
            "--renew-anon-volumes", "admin-web", admin_dev=development,
        ), cwd=ROOT, check=True,
    )
    # Re-resolve the recreated service's Docker address and enable HMR upgrades.
    compose(profile, "exec", "-T", "reverse-proxy", "nginx", "-t")
    compose(profile, "exec", "-T", "reverse-proxy", "nginx", "-s", "reload")
    if development:
        ADMIN_DEV_MARKER.parent.mkdir(parents=True, exist_ok=True)
        ADMIN_DEV_MARKER.write_text("Vite hot reload enabled by local_stack.py admin-dev\n", encoding="utf-8")
    else:
        ADMIN_DEV_MARKER.unlink(missing_ok=True)
    print(f"Admin web {'development (hot reload)' if development else 'static bundle'}: https://admin.minduel.local")


def stop() -> None:
    """Stop only the named local stack while retaining its durable volumes."""
    values = environment()
    before = _project_volumes()
    compose(values["MINDUEL_NETWORK_PROFILE"], "down", "--timeout", "30", "--remove-orphans")
    removed = before - _project_volumes()
    if removed:
        raise RuntimeError(f"local stop unexpectedly removed data volumes: {sorted(removed)}")
    print(f"Minduel local stack stopped cleanly; preserved {len(before)} named data volume(s).")


def _project_volumes() -> set[str]:
    result = subprocess.run(
        ["docker", "volume", "ls", "--filter", f"label=com.docker.compose.project={PROJECT}", "--format", "{{.Name}}"],
        cwd=ROOT, capture_output=True, text=True, check=True,
    )
    return {line.strip() for line in result.stdout.splitlines() if line.strip()}


def reset(confirmation: str | None) -> None:
    values = environment()
    stack_mode = current_stack_mode()
    expected = "RESET MINDUEL LOCAL"
    if confirmation is None and sys.stdin.isatty():
        confirmation = input(f"Type {expected!r} to delete only '{PROJECT}' volumes: ")
    if confirmation != expected:
        raise RuntimeError("local reset confirmation did not match; no volumes were deleted")
    compose(values["MINDUEL_NETWORK_PROFILE"], "down", "--volumes", "--remove-orphans")
    generate_local_environment(
        force=True,
        profile=values["MINDUEL_NETWORK_PROFILE"],
        lan_ip=values["MINDUEL_LAN_IP"],
    )
    print("Rotated ignored local-only credentials after confirmed volume deletion.")
    start(stack_mode=stack_mode)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Authoritative lifecycle command for the Minduel local Compose stack."
    )
    subparsers = parser.add_subparsers(dest="command", required=True)
    start_parser = subparsers.add_parser("start", help="build, start, migrate, seed and health-check the stack")
    start_parser.add_argument("--profile", choices=tuple(COMPOSE_PROFILES), help="emulator or physical-device LAN networking")
    start_parser.add_argument("--lan-ip", help="private host IPv4 address required by the LAN profile")
    start_parser.add_argument("--build-missing", action="store_true", help="reuse existing service images and build only missing ones")
    start_parser.add_argument("--mode", choices=STACK_MODES, default="lean", help="lean Android stack or full observability stack")
    subparsers.add_parser("stop", help="stop the stack without deleting its volumes")
    dev_parser = subparsers.add_parser("admin-dev", help="enable admin UI hot reload on the running local stack")
    dev_parser.add_argument("--disable", action="store_true", help="return the admin service to its static bundle")
    subparsers.add_parser("validate", help="validate configuration, pull pinned external images and build every local image")
    status_parser = subparsers.add_parser("status", help="summarize local runtime and durable-state health")
    status_parser.add_argument("--json", action="store_true", help="emit machine-readable JSON")
    status_parser.add_argument("--strict", action="store_true", help="return non-zero unless every service and readiness probe is healthy")
    reset_parser = subparsers.add_parser("reset", help="delete, recreate and reseed local volumes")
    reset_parser.add_argument("--confirm", help="required exact reset confirmation in non-interactive use")
    arguments = parser.parse_args(argv)

    try:
        if arguments.command == "start":
            start(arguments.profile, arguments.lan_ip, build_missing=arguments.build_missing, stack_mode=arguments.mode)
        elif arguments.command == "stop":
            stop()
        elif arguments.command == "admin-dev":
            admin_development(disable=arguments.disable)
        elif arguments.command == "validate":
            preflight(environment())
        elif arguments.command == "status":
            report = local_status(environment())
            if arguments.json:
                print(json.dumps(report, indent=2, sort_keys=True))
            else:
                print_status(report)
            if arguments.strict and (
                report["healthyContainers"] != report["expectedContainers"]
                or report["backendReadiness"] != "UP"
            ):
                return 2
        else:
            reset(arguments.confirm)
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
