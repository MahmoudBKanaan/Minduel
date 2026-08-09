#!/usr/bin/env python3
"""Rotate only the ignored local administrator assertion key atomically."""
from __future__ import annotations

import base64
import os
from pathlib import Path
import secrets
import tempfile


ROOT = Path(__file__).resolve().parents[1]
ENVIRONMENT = ROOT / ".env.local"
VARIABLE = "ADMIN_LOCAL_PROVIDER_KEY"


def main() -> int:
    lines = ENVIRONMENT.read_text(encoding="utf-8").splitlines()
    replacement = base64.b64encode(secrets.token_bytes(32)).decode("ascii")
    matches = 0
    rendered: list[str] = []
    for line in lines:
        if line.startswith(VARIABLE + "="):
            rendered.append(f"{VARIABLE}={replacement}")
            matches += 1
        else:
            rendered.append(line)
    if matches != 1:
        raise RuntimeError(f"expected exactly one {VARIABLE} entry; observed {matches}")
    temporary_name: str | None = None
    try:
        with tempfile.NamedTemporaryFile(
            mode="w", encoding="utf-8", newline="\n", dir=ROOT, prefix=".env.local.", delete=False
        ) as temporary:
            temporary.write("\n".join(rendered) + "\n")
            temporary_name = temporary.name
        os.chmod(temporary_name, 0o600)
        os.replace(temporary_name, ENVIRONMENT)
    finally:
        if temporary_name and Path(temporary_name).exists():
            Path(temporary_name).unlink()
    print("Rotated the ignored local administrator assertion key.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
