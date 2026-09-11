#!/usr/bin/env python3
"""Create the repository's isolated, exactly supported Python tool environment."""
from __future__ import annotations

import argparse
import subprocess
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
REQUIREMENTS = ROOT / "requirements.txt"
SUPPORTED_PYTHON = (3, 13, 14)


def venv_python(environment: Path) -> Path:
    return environment / ("Scripts/python.exe" if sys.platform == "win32" else "bin/python")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Create .venv and install the pinned Minduel test/tool dependencies."
    )
    parser.add_argument("--venv", type=Path, default=ROOT / ".venv")
    arguments = parser.parse_args(argv)

    actual = sys.version_info[:3]
    if actual != SUPPORTED_PYTHON:
        required = ".".join(map(str, SUPPORTED_PYTHON))
        found = ".".join(map(str, actual))
        print(f"ERROR: Python {required} is required; found {found}", file=sys.stderr)
        return 1
    if not REQUIREMENTS.is_file():
        print(f"ERROR: pinned dependency file is missing: {REQUIREMENTS}", file=sys.stderr)
        return 1

    environment = arguments.venv.resolve()
    subprocess.run([sys.executable, "-m", "venv", str(environment)], cwd=ROOT, check=True)
    subprocess.run(
        [
            str(venv_python(environment)),
            "-m",
            "pip",
            "install",
            "--disable-pip-version-check",
            "--requirement",
            str(REQUIREMENTS),
        ],
        cwd=ROOT,
        check=True,
    )
    print(f"Python tool environment ready: {environment}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
