#!/usr/bin/env python3
"""Generate the ignored root .env.local from documented local-only defaults."""
from __future__ import annotations

import argparse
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
    "REDIS_PASSWORD",
    "LIVEKIT_API_KEY",
    "LIVEKIT_API_SECRET",
    "TURN_PASSWORD",
    "BACKEND_SIGNING_KEY",
    "GRAFANA_ADMIN_PASSWORD",
}


def local_secret(length: int = 48) -> str:
    alphabet = string.ascii_letters + string.digits
    return "local-" + "".join(secrets.choice(alphabet) for _ in range(length))


def generate(*, force: bool = False) -> Path:
    if DESTINATION.exists() and not force:
        return DESTINATION
    if not TEMPLATE.is_file():
        raise RuntimeError(f"local environment template is missing: {TEMPLATE}")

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
        output.append(f"{name}={local_secret() if name in SECRET_VARIABLES else value}")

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
    arguments = parser.parse_args()
    try:
        destination = generate(force=arguments.force)
    except (OSError, RuntimeError) as error:
        print(f"ERROR: {error}")
        return 1
    print(f"Local environment is ready: {destination}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
