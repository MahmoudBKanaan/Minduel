#!/usr/bin/env python3
"""Build and statically verify every source component required for local review."""
from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


@dataclass(frozen=True)
class Check:
    name: str
    cwd: Path
    command: tuple[str, ...]


def executable(name: str) -> str:
    if os.name == "nt":
        candidate = shutil.which(f"{name}.cmd") or shutil.which(f"{name}.exe")
        if candidate:
            return candidate
    return shutil.which(name) or name


def plan() -> tuple[Check, ...]:
    maven = str(ROOT / "backend" / ("mvnw.cmd" if os.name == "nt" else "mvnw"))
    gradle = str(ROOT / "android" / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    pnpm = executable("pnpm")
    docker = executable("docker")
    terraform = executable("terraform")
    python = sys.executable
    return (
        Check("globally versioned Flyway migration checksums", ROOT, (python, "scripts/verify-database-migrations.py")),
        Check("backend clean verification", ROOT / "backend", (maven, "clean", "verify", "--batch-mode", "--no-transfer-progress")),
        Check("Android clean verification", ROOT / "android", (gradle, "clean", "test", "lint", "assembleLocalReviewDebug", "--no-daemon", "--console=plain")),
        Check("admin locked install", ROOT / "admin-web", (pnpm, "install", "--frozen-lockfile")),
        Check("admin typecheck", ROOT / "admin-web", (pnpm, "typecheck")),
        Check("admin lint", ROOT / "admin-web", (pnpm, "lint")),
        Check("admin unit tests", ROOT / "admin-web", (pnpm, "test")),
        Check("admin production bundle", ROOT / "admin-web", (pnpm, "build")),
        Check("root Python repository, contract, infrastructure and policy tests", ROOT, (python, "-m", "pytest", "tests", "tools", "scripts", "-q")),
        Check("REST/WebSocket implementation contract", ROOT, (python, "scripts/verify-contract-implementation.py", "--root", ".")),
        Check("generated-client contract digest", ROOT, (executable("node"), "tools/contracts/check_generated_client_drift.mjs")),
        Check("local Compose static configuration", ROOT, (docker, "compose", "--env-file", "infrastructure/compose/.env.local.example", "-f", "infrastructure/compose/compose.yaml", "config", "--quiet")),
        Check("Terraform recursive formatting", ROOT, (terraform, "-chdir=infrastructure/terraform", "fmt", "-check", "-recursive")),
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--list", action="store_true", help="print the immutable ordered plan without executing it")
    arguments = parser.parse_args(argv)
    checks = plan()
    if arguments.list:
        for index, check in enumerate(checks, 1):
            print(f"{index:02d}. {check.name}: [{check.cwd}] {' '.join(check.command)}")
        return 0

    for index, check in enumerate(checks, 1):
        if not check.cwd.is_dir():
            print(f"ERROR: [{index}/{len(checks)}] missing working directory: {check.cwd}", file=sys.stderr)
            return 1
        print(f"\n[{index}/{len(checks)}] {check.name}", flush=True)
        print(f"+ [{check.cwd}] {' '.join(check.command)}", flush=True)
        try:
            completed = subprocess.run(check.command, cwd=check.cwd, check=False)
        except OSError as error:
            print(f"ERROR: {check.name}: {error}", file=sys.stderr)
            return 1
        if completed.returncode != 0:
            print(f"ERROR: {check.name} failed with exit code {completed.returncode}", file=sys.stderr)
            return completed.returncode or 1
    print("\nverify-local-source passed: backend JAR, Android APK, admin bundle, contracts and infrastructure source checks are valid.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
