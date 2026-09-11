#!/usr/bin/env python3
"""Destructive clean-volume orchestration for local acceptance items 301-325."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import traceback

import local_stack
from e2e_failure_evidence import collect_failure_bundle, redact as redact_evidence


ROOT = Path(__file__).resolve().parents[1]
RESET_CONFIRMATION = "RESET MINDUEL LOCAL"


class AcceptanceRun:
    def __init__(self, evidence: Path) -> None:
        self.evidence = evidence
        self.evidence.mkdir(parents=True, exist_ok=False)
        self.results: list[dict[str, object]] = []
        self.environment = os.environ.copy()
        self.environment["MINDUEL_LIVE_ACCEPTANCE"] = "1"
        self.environment["PYTHONPATH"] = str(ROOT)
        jdk = Path.home() / ".jdks" / "temurin-25"
        if (jdk / "bin" / "java.exe").is_file():
            self.environment["JAVA_HOME"] = str(jdk)
            self.environment["PATH"] = str(jdk / "bin") + os.pathsep + self.environment.get("PATH", "")

    def command(self, name: str, argv: list[str], cwd: Path = ROOT, *, required: bool = True) -> bool:
        log = self.evidence / f"{name}.log"
        started = datetime.now(timezone.utc)
        print(f"[{name}] {' '.join(argv)}")
        try:
            with log.open("w", encoding="utf-8", errors="replace") as stream:
                completed = subprocess.run(
                    argv,
                    cwd=cwd,
                    env=self.environment,
                    stdout=stream,
                    stderr=subprocess.STDOUT,
                    text=True,
                    check=False,
                )
            return_code = completed.returncode
            error = None
        except OSError as exception:
            return_code = 127
            error = str(exception)
            log.write_text(traceback.format_exc(), encoding="utf-8")
        self.results.append({
            "name": name,
            "required": required,
            "command": argv,
            "workingDirectory": str(cwd),
            "startedAt": started.isoformat(),
            "finishedAt": datetime.now(timezone.utc).isoformat(),
            "exitCode": return_code,
            "error": error,
            "log": log.name,
        })
        if return_code != 0:
            device_expected = any(marker in name for marker in ("device", "android", "accessibility"))
            collect_failure_bundle(self.evidence, name, device_expected=device_expected)
        return return_code == 0

    def collect(self) -> None:
        """Always collect runtime state and logs, including after startup/test failure."""
        try:
            values = local_stack.environment()
            profile = values["MINDUEL_NETWORK_PROFILE"]
            status = local_stack.local_status(values)
            (self.evidence / "local-status.json").write_text(
                json.dumps(status, indent=2, sort_keys=True) + "\n", encoding="utf-8"
            )
            for name, arguments in {
                "compose-ps.json": ("ps", "--format", "json"),
                "compose-services.txt": ("config", "--services"),
                "compose-logs.txt": ("logs", "--no-color", "--timestamps"),
            }.items():
                result = local_stack.compose_result(profile, *arguments)
                (self.evidence / name).write_text(
                    redact_evidence(
                        result.stdout + (("\nSTDERR:\n" + result.stderr) if result.stderr else ""),
                        values,
                    ),
                    encoding="utf-8",
                    errors="replace",
                )
        except Exception:
            (self.evidence / "collection-error.txt").write_text(traceback.format_exc(), encoding="utf-8")

        report_root = self.evidence / "test-reports"
        for source in ROOT.glob("backend/*/target/surefire-reports"):
            destination = report_root / source.parents[1].name
            if source.is_dir():
                shutil.copytree(source, destination, dirs_exist_ok=True)

    def write_manifest(self) -> None:
        failed = [result["name"] for result in self.results if result["required"] and result["exitCode"] != 0]
        manifest = {
            "schemaVersion": "1.0",
            "scope": "full-local-operation-only",
            "syntheticDataOnly": True,
            "liveKitCloudUsed": False,
            "generatedAt": datetime.now(timezone.utc).isoformat(),
            "result": "PASS" if not failed else "FAIL",
            "failedRequiredSteps": failed,
            "steps": self.results,
        }
        (self.evidence / "manifest.json").write_text(
            json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8"
        )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description=(
            "Reset the named Minduel local volumes, build/start/migrate/seed the complete stack, "
            "run live REST and WebSocket clients, and prove real LiveKit/Coturn media."
        )
    )
    parser.add_argument("--confirm", required=True, help=f"must be exactly {RESET_CONFIRMATION!r}")
    parser.add_argument("--evidence-dir", type=Path, help="override the timestamped evidence directory")
    parser.add_argument("--stop-after", action="store_true", help="stop containers after evidence collection")
    arguments = parser.parse_args(argv)
    if arguments.confirm != RESET_CONFIRMATION:
        parser.error("confirmation did not match; no data was deleted")

    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (arguments.evidence_dir or ROOT / "build" / "evidence" / "local-acceptance" / stamp).resolve()
    run = AcceptanceRun(evidence)
    python = sys.executable
    backend = ROOT / "backend"
    mvnw = str(backend / ("mvnw.cmd" if os.name == "nt" else "mvnw"))
    startup_ok = False
    try:
        startup_ok = run.command(
            "stack-reset-start-seed",
            [python, str(ROOT / "scripts" / "local_stack.py"), "reset", "--confirm", RESET_CONFIRMATION],
        )
        if startup_ok:
            run.environment.update(local_stack.environment())
            run.environment["PLAYWRIGHT_LIVE_ADMIN"] = "1"
            run.environment.setdefault("PLAYWRIGHT_BASE_URL", "https://admin.minduel.local")
            run.environment["PLAYWRIGHT_OUTPUT_DIR"] = str(evidence / "playwright-artifacts")
            run.command(
                "live-rest-contracts",
                [python, "-m", "pytest", "tests/local/test_live_rest_contracts.py", "-q", "--junitxml", str(evidence / "live-rest.junit.xml")],
            )
            run.command(
                "live-websocket-edge-contracts",
                [python, "-m", "pytest", "tests/local/test_live_websocket_contract.py", "-q", "--junitxml", str(evidence / "live-websocket.junit.xml")],
            )
            run.command(
                "local-security-negative-suite",
                [python, str(ROOT / "scripts" / "run_local_security_negative.py"), "--evidence-dir", str(evidence / "security-negative")],
            )
            run.command(
                "workstation-capacity-discovery",
                [python, str(ROOT / "scripts" / "run_local_capacity.py"), "--confirm", "RUN MINDUEL LOCAL LOAD", "--evidence-dir", str(evidence / "local-capacity")],
            )
            # This boots the complete application with real PostgreSQL/Redis/mail/LiveKit and
            # creates a durable battle to prove event sequence, ACK, replay and snapshot recovery.
            run.command(
                "websocket-sequence-replay-integration",
                [mvnw, "-pl", "application", "-am", "-Pdatabase-integration", "-Dtest=MinduelApplicationTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"],
                cwd=backend,
            )
            run.command(
                "redis-restart-loss-resilience",
                [
                    python,
                    str(ROOT / "scripts" / "local_redis_resilience.py"),
                    "--confirm",
                    "DISRUPT MINDUEL LOCAL REDIS",
                ],
            )
            run.command(
                "postgres-backup-restore-invariants",
                [python, str(ROOT / "scripts" / "local_database.py"), "acceptance"],
            )
            run.command(
                "safety-report-block-leave-exclusion",
                [
                    mvnw,
                    "-pl", "safety,profile,battle",
                    "-am",
                    "-Dtest=CreateReportIntegrationTest,BlockIntegrationTest,LeaveBattleUseCaseTest,LeaveBattleCommandHandlerTest",
                    "-Dsurefire.failIfNoSpecifiedTests=false",
                    "test",
                ],
                cwd=backend,
            )
            run.command(
                "admin-complete-rbac-playwright",
                [
                    "pnpm", "exec", "playwright", "test",
                    "src/test/e2e/admin-rbac-matrix-live.spec.ts",
                ],
                cwd=ROOT / "admin-web",
            )
            run.command(
                "livekit-coturn-encrypted-media",
                [mvnw, "-pl", "battle", "-am", "-Dtest=Phase8EncryptedMediaNetworkIntegrationTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"],
                cwd=backend,
            )
            run.command(
                "extended-battle-and-audio-e2e",
                [
                    python,
                    str(ROOT / "scripts" / "run_extended_e2e.py"),
                    "--scenario", "three-strike",
                    "--scenario", "five-strike",
                    "--scenario", "double-disqualification",
                    "--scenario", "tie",
                    "--scenario", "zero-score",
                    "--scenario", "maximum-score",
                    "--scenario", "duplicate-command",
                    "--scenario", "timeout",
                    "--scenario", "progression-cap",
                    "--scenario", "audio-e2e",
                    "--evidence-dir", str(evidence / "extended-backend-e2e"),
                ],
            )
            run.command(
                "two-device-android-e2e",
                [
                    python,
                    str(ROOT / "scripts" / "run_android_e2e.py"),
                    "--build",
                    "--scenario", "first-run-en",
                    "--scenario", "competition-match",
                    "--evidence-dir", str(evidence / "android-e2e-setup"),
                ],
            )
            run.command(
                "device-accessibility-localisation-evidence",
                [python, str(ROOT / "scripts" / "run_accessibility_e2e.py"), "--skip-build", "--evidence-dir", str(evidence / "accessibility")],
            )
            run.command(
                "two-device-route-network-restart-e2e",
                [
                    python,
                    str(ROOT / "scripts" / "run_extended_e2e.py"),
                    "--scenario", "audio-route-change",
                    "--scenario", "direct-network-reconnect",
                    "--scenario", "backend-restart",
                    "--evidence-dir", str(evidence / "extended-device-e2e"),
                ],
            )
            run.command(
                "two-device-android-e2e-completion",
                [
                    python,
                    str(ROOT / "scripts" / "run_android_e2e.py"),
                    "--scenario", "ten-round-all-fair",
                    "--scenario", "random-match",
                    "--evidence-dir", str(evidence / "android-e2e-completion"),
                ],
            )
            run.command(
                "two-device-safety-privacy-e2e",
                [
                    python,
                    str(ROOT / "scripts" / "run_safety_privacy_e2e.py"),
                    "--evidence-dir", str(evidence / "safety-privacy-device-e2e"),
                ],
            )
        else:
            run.results.append({
                "name": "network-contract-and-media-tests",
                "required": True,
                "exitCode": 125,
                "error": "not run because the complete stack did not become ready",
            })
    finally:
        run.collect()
        run.write_manifest()
        if arguments.stop_after:
            try:
                local_stack.stop()
            except Exception:
                (evidence / "stop-error.txt").write_text(traceback.format_exc(), encoding="utf-8")

    failed = [item for item in run.results if item.get("required") and item.get("exitCode") != 0]
    print(f"Evidence: {evidence}")
    print("Local acceptance: " + ("PASS" if not failed else "FAIL"))
    return 0 if not failed else 1


if __name__ == "__main__":
    raise SystemExit(main())
