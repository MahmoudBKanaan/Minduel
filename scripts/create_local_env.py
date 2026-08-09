#!/usr/bin/env python3
"""Generate the ignored root .env.local from documented local-only defaults."""
from __future__ import annotations

import argparse
import base64
import ipaddress
import os
import secrets
import string
import tempfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
TEMPLATE = ROOT / "infrastructure" / "compose" / ".env.local.example"
DESTINATION = ROOT / ".env.local"
SECRET_VARIABLES = {
    "POSTGRES_PASSWORD",
    "POSTGRES_MIGRATOR_PASSWORD",
    "POSTGRES_RUNTIME_PASSWORD",
    "REDIS_PASSWORD",
    "LIVEKIT_API_KEY",
    "LIVEKIT_API_SECRET",
    "TURN_PASSWORD",
    "BACKEND_SIGNING_KEY",
    "REFRESH_HMAC_KEY",
    "IDENTITY_HMAC_KEY",
    "IDENTITY_ENCRYPTION_KEY",
    "LOCAL_PROVIDER_KEY",
    "ADMIN_LOCAL_PROVIDER_KEY",
    "GRAFANA_ADMIN_PASSWORD",
}
BINARY_SECRET_VARIABLES = {
    "REFRESH_HMAC_KEY",
    "IDENTITY_HMAC_KEY",
    "IDENTITY_ENCRYPTION_KEY",
    "LOCAL_PROVIDER_KEY",
    "ADMIN_LOCAL_PROVIDER_KEY",
}
NETWORK_PROFILE_VARIABLE = "MINDUEL_NETWORK_PROFILE"
LAN_IP_VARIABLE = "MINDUEL_LAN_IP"


def local_secret(length: int = 48) -> str:
    alphabet = string.ascii_letters + string.digits
    return "local-" + "".join(secrets.choice(alphabet) for _ in range(length))


def binary_secret() -> str:
    return base64.b64encode(secrets.token_bytes(32)).decode("ascii")


def parse_values(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    if not path.is_file():
        return values
    for number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise RuntimeError(f"{path}:{number}: expected NAME=VALUE")
        name, value = line.split("=", 1)
        if name in values:
            raise RuntimeError(f"{path}:{number}: duplicate {name}")
        values[name] = value
    return values


def validate_network(profile: str, lan_ip: str) -> None:
    if profile not in {"emulator", "lan"}:
        raise RuntimeError("local network profile must be 'emulator' or 'lan'")
    try:
        address = ipaddress.ip_address(lan_ip)
    except ValueError as error:
        raise RuntimeError(f"invalid MINDUEL_LAN_IP: {lan_ip}") from error
    if address.version != 4:
        raise RuntimeError("MINDUEL_LAN_IP must be an IPv4 address")
    if profile == "emulator" and str(address) != "127.0.0.1":
        raise RuntimeError("emulator profile requires MINDUEL_LAN_IP=127.0.0.1")
    if profile == "lan" and (not address.is_private or address.is_loopback or address.is_unspecified):
        raise RuntimeError("LAN profile requires a non-loopback private IPv4 address assigned to this host")


def generate(
    *, force: bool = False, profile: str | None = None, lan_ip: str | None = None
) -> Path:
    if not TEMPLATE.is_file():
        raise RuntimeError(f"local environment template is missing: {TEMPLATE}")

    existing = parse_values(DESTINATION)
    template_values = parse_values(TEMPLATE)
    selected_profile = profile or existing.get(NETWORK_PROFILE_VARIABLE, "emulator")
    selected_lan_ip = lan_ip or existing.get(LAN_IP_VARIABLE, "127.0.0.1")
    validate_network(selected_profile, selected_lan_ip)

    if (
        DESTINATION.exists()
        and not force
        and existing.get(NETWORK_PROFILE_VARIABLE) == selected_profile
        and existing.get(LAN_IP_VARIABLE) == selected_lan_ip
        and set(existing) == set(template_values)
    ):
        return DESTINATION

    output: list[str] = []
    seen: set[str] = set()
    for number, raw in enumerate(TEMPLATE.read_text(encoding="utf-8").splitlines(), 1):
        if not raw or raw.startswith("#"):
            output.append(raw)
            continue
        if "=" not in raw:
            raise RuntimeError(f"{TEMPLATE}:{number}: expected NAME=VALUE")
        name, value = raw.split("=", 1)
        if name in seen:
            raise RuntimeError(f"{TEMPLATE}:{number}: duplicate {name}")
        seen.add(name)
        if name == NETWORK_PROFILE_VARIABLE:
            rendered = selected_profile
        elif name == LAN_IP_VARIABLE:
            rendered = selected_lan_ip
        elif name in SECRET_VARIABLES:
            if force or not existing.get(name):
                rendered = binary_secret() if name in BINARY_SECRET_VARIABLES else local_secret()
            else:
                rendered = existing[name]
        else:
            rendered = existing.get(name, value) if not force else value
        output.append(f"{name}={rendered}")

    temporary_name: str | None = None
    try:
        with tempfile.NamedTemporaryFile(
            mode="w", encoding="utf-8", newline="\n", dir=ROOT, prefix=".env.local.", delete=False
        ) as temporary:
            temporary.write("\n".join(output) + "\n")
            temporary_name = temporary.name
        os.chmod(temporary_name, 0o600)
        os.replace(temporary_name, DESTINATION)
    finally:
        if temporary_name and Path(temporary_name).exists():
            Path(temporary_name).unlink()
    return DESTINATION


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--force", action="store_true", help="rotate all generated local credentials")
    parser.add_argument("--profile", choices=("emulator", "lan"), help="local device network profile")
    parser.add_argument("--lan-ip", help="private host IPv4 address required by the LAN profile")
    arguments = parser.parse_args()
    try:
        destination = generate(
            force=arguments.force, profile=arguments.profile, lan_ip=arguments.lan_ip
        )
    except (OSError, RuntimeError) as error:
        print(f"ERROR: {error}")
        return 1
    print(f"Local environment is ready: {destination}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
