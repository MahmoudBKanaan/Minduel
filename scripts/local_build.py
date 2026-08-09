#!/usr/bin/env python3
"""Clean-build all local deliverables and Compose images."""
from __future__ import annotations

import os
import hashlib
import json
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


def run(command: list[str], cwd: Path) -> None:
    print(f"+ [{cwd}] {' '.join(command)}", flush=True)
    subprocess.run(command, cwd=cwd, check=True)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def write_artifact_manifest() -> Path:
    apk = ROOT / "android/app/build/outputs/apk/productionStandardLayout/localReview/app-production-standardLayout-localReview.apk"
    jars = sorted((ROOT / "backend/application/target").glob("*.jar"))
    artifacts = [apk, *[jar for jar in jars if not jar.name.endswith("-sources.jar")]]
    missing = [str(path) for path in artifacts if not path.is_file()]
    if missing or not apk.is_file():
        raise RuntimeError(f"local-build artifact is missing: {missing or apk}")
    manifest = {
        "schemaVersion": "1.0",
        "builtAt": datetime.now(timezone.utc).isoformat(),
        "commitId": subprocess.run(
            ["git", "rev-parse", "HEAD"], cwd=ROOT, capture_output=True, text=True, check=True
        ).stdout.strip(),
        "artifacts": [
            {"path": str(path.relative_to(ROOT)).replace("\\", "/"), "bytes": path.stat().st_size, "sha256": sha256(path)}
            for path in artifacts
        ],
    }
    target = ROOT / "build/local-build/artifacts.json"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return target


def main() -> int:
    maven = str(ROOT / "backend" / ("mvnw.cmd" if os.name == "nt" else "mvnw"))
    gradle = str(ROOT / "android" / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    try:
        run([sys.executable, str(ROOT / "scripts" / "verify_local_security_boundary.py")], ROOT)
        run([maven, "--batch-mode", "--no-transfer-progress", "clean", "package", "-DskipTests"], ROOT / "backend")
        run([gradle, "--no-daemon", "clean", "assembleLocalReviewDebug"], ROOT / "android")
        pnpm = "pnpm.cmd" if os.name == "nt" else "pnpm"
        run([pnpm, "build"], ROOT / "admin-web")
        run([sys.executable, str(ROOT / "scripts" / "local_stack.py"), "validate"], ROOT)
        manifest = write_artifact_manifest()
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        print(f"ERROR: local build failed: {error}", file=sys.stderr)
        return 1
    print(f"Minduel local build complete; immutable artifact manifest: {manifest}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
