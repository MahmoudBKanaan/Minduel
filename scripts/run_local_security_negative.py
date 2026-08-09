#!/usr/bin/env python3
"""Run the deployed and authoritative-domain local security negative suite (checklist 322)."""
from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args(argv)
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build" / "evidence" / "security-negative" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    environment = os.environ.copy()
    environment["MINDUEL_LIVE_ACCEPTANCE"] = "1"
    environment["PYTHONPATH"] = str(ROOT)
    jdk = Path.home() / ".jdks" / "temurin-25"
    if (jdk / "bin" / "java.exe").is_file():
        environment["JAVA_HOME"] = str(jdk)
        environment["PATH"] = str(jdk / "bin") + os.pathsep + environment.get("PATH", "")
    mvnw = str(BACKEND / ("mvnw.cmd" if os.name == "nt" else "mvnw"))

    commands = [
        (
            "deployed-negative-boundary",
            [sys.executable, "-m", "pytest", "tests/local/test_live_security_negative.py", "tests/local/test_live_websocket_contract.py", "-q", "--junitxml", str(evidence / "live-security.junit.xml")],
            ROOT,
            ["BOLA/IDOR", "command forgery", "oversized payloads", "injection", "account enumeration", "WebSocket limits"],
        ),
        (
            "participant-authorization-matrix",
            [mvnw, "-pl", "common", "-am", "-Dtest=GeneratedBolaBflaAuthorizationTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"],
            BACKEND,
            ["BOLA/IDOR", "BFLA"],
        ),
        (
            "battle-command-and-concealment",
            [
                mvnw, "-pl", "battle", "-am",
                "-Dtest=SubmitPeerScoreCommandHandlerTest,BattleScoringAndResultParameterizedTest,LockAndRevealScoresServiceTest,BattleProjectionServiceTest,NoLiveStrikeDisclosureTest,WebSocketDdosControlledAbuseTest",
                "-Dsurefire.failIfNoSpecifiedTests=false", "test",
            ],
            BACKEND,
            ["command forgery", "stale sequence", "score duplication", "early reveal", "strike leakage", "oversized payloads"],
        ),
        (
            "catalogue-injection",
            [mvnw, "-pl", "catalogue", "-am", "-Dtest=CatalogueSearchIntegrationTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"],
            BACKEND,
            ["SQL/command injection", "search input is treated as data"],
        ),
    ]
    results = []
    for name, command, cwd, coverage in commands:
        print(f"[{name}] {' '.join(command)}")
        started = datetime.now(timezone.utc)
        completed = subprocess.run(command, cwd=cwd, env=environment, text=True, capture_output=True, check=False)
        log = evidence / f"{name}.log"
        log.write_text(completed.stdout + completed.stderr, encoding="utf-8", errors="replace")
        results.append({
            "name": name,
            "coverage": coverage,
            "exitCode": completed.returncode,
            "startedAt": started.isoformat(),
            "finishedAt": datetime.now(timezone.utc).isoformat(),
            "log": log.name,
        })

    failed = [result["name"] for result in results if result["exitCode"]]
    manifest = {
        "checklist": 322,
        "scope": "local synthetic-data security negative suite",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "result": "FAIL" if failed else "PASS",
        "failed": failed,
        "results": results,
    }
    (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    if failed:
        collect_failure_bundle(evidence, "security-negative")
    print(json.dumps(manifest, indent=2))
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
