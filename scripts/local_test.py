#!/usr/bin/env python3
"""Run the non-destructive source and live local acceptance test set."""
from __future__ import annotations

from datetime import datetime, timezone
import json
import os
from pathlib import Path
import subprocess
import sys

import local_stack
from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]


def execute(name: str, command: list[str], *, cwd: Path, environment: dict[str, str], evidence: Path) -> dict[str, object]:
    print(f"\n== {name} ==\n+ [{cwd}] {' '.join(command)}", flush=True)
    completed = subprocess.run(command, cwd=cwd, env=environment, check=False)
    result = {"name": name, "exitCode": completed.returncode, "passed": completed.returncode == 0}
    (evidence / f"{name}.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    return result


def main() -> int:
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = ROOT / "build" / "evidence" / "local-test" / stamp
    evidence.mkdir(parents=True, exist_ok=True)
    python = sys.executable
    backend = ROOT / "backend"
    maven = str(backend / ("mvnw.cmd" if os.name == "nt" else "mvnw"))
    environment = os.environ.copy()
    environment.update(local_stack.environment())
    environment.update({
        "PLAYWRIGHT_LIVE_ADMIN": "1",
        "PLAYWRIGHT_BASE_URL": "https://admin.minduel.local",
        "PLAYWRIGHT_OUTPUT_DIR": str(evidence / "playwright"),
    })
    prerequisites = [
        ("source-verification", [python, str(ROOT / "scripts" / "verify_local_source.py")], ROOT),
        ("live-stack-readiness", [python, str(ROOT / "scripts" / "local_stack.py"), "status", "--strict"], ROOT),
    ]
    tests = [
        ("live-rest", [python, "-m", "pytest", "tests/local/test_live_rest_contracts.py", "-q", "--junitxml", str(evidence / "live-rest.junit.xml")], ROOT),
        ("live-websocket", [python, "-m", "pytest", "tests/local/test_live_websocket_contract.py", "-q", "--junitxml", str(evidence / "live-websocket.junit.xml")], ROOT),
        ("livekit-coturn", [maven, "-pl", "battle", "-am", "-Dtest=Phase8EncryptedMediaNetworkIntegrationTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"], backend),
        ("admin-e2e", ["pnpm", "run", "test:e2e"], ROOT / "admin-web"),
        (
            "android-two-client-e2e",
            [
                python, str(ROOT / "scripts" / "run_android_e2e.py"), "--build",
                "--scenario", "first-run-en", "--scenario", "competition-match",
                "--scenario", "ten-round-all-fair", "--scenario", "random-match",
                "--evidence-dir", str(evidence / "android"),
            ],
            ROOT,
        ),
    ]
    results: list[dict[str, object]] = []
    for name, command, cwd in prerequisites:
        result = execute(name, command, cwd=cwd, environment=environment, evidence=evidence)
        results.append(result)
        if not result["passed"]:
            break
    else:
        for name, command, cwd in tests:
            results.append(execute(name, command, cwd=cwd, environment=environment, evidence=evidence))

    passed = len(results) == len(prerequisites) + len(tests) and all(result["passed"] for result in results)
    manifest = {
        "schemaVersion": "1.0",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "destructive": False,
        "results": results,
        "result": "PASS" if passed else "FAIL",
    }
    (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    if not passed:
        collect_failure_bundle(evidence, "local-test", device_expected=any(result["name"] == "android-two-client-e2e" for result in results))
    print(f"\nlocal-test result={manifest['result']} evidence={evidence}")
    return 0 if passed else 1


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, RuntimeError) as error:
        print(f"ERROR: local-test could not start: {error}", file=sys.stderr)
        raise SystemExit(1)
