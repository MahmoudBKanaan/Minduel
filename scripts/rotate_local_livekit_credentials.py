#!/usr/bin/env python3
"""Rotate ignored local LiveKit credentials atomically without printing them."""
from __future__ import annotations

import os
from pathlib import Path
import secrets
import tempfile


ROOT = Path(__file__).resolve().parents[1]
ENVIRONMENT = ROOT / ".env.local"
REPLACEMENTS = {
    "LIVEKIT_API_KEY": lambda: "local-" + secrets.token_urlsafe(24),
    "LIVEKIT_API_SECRET": lambda: "local-" + secrets.token_urlsafe(48),
}


def main() -> int:
    lines = ENVIRONMENT.read_text(encoding="utf-8").splitlines()
    values = {name: factory() for name, factory in REPLACEMENTS.items()}
    counts = {name: 0 for name in REPLACEMENTS}
    rendered: list[str] = []
    for line in lines:
        name = line.partition("=")[0]
        if name in values:
            rendered.append(f"{name}={values[name]}")
            counts[name] += 1
        else:
            rendered.append(line)
    invalid = {name: count for name, count in counts.items() if count != 1}
    if invalid:
        raise RuntimeError(f"expected exactly one entry for each LiveKit credential: {invalid}")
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
    print("Rotated the ignored local LiveKit credentials.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
