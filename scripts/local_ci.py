#!/usr/bin/env python3
"""Fail-closed, cross-platform local CI orchestrator for Minduel."""
from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
import time
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
EVIDENCE_ROOT = ROOT / "build" / "local-ci"

# Embedded Windows Python distributions can omit the working directory from
# sys.path. Ensure repository packages such as ``tools`` remain importable in
# pytest subprocesses without depending on the host Python installation.
_python_path = os.environ.get("PYTHONPATH")
os.environ["PYTHONPATH"] = (
    str(ROOT) if not _python_path else str(ROOT) + os.pathsep + _python_path
)


@dataclass(frozen=True)
class Check:
    name: str
    cwd: Path
    command: tuple[str, ...]
    tools: tuple[str, ...] = ()
    environment: tuple[str, ...] = ()
    expected_stdout: str | None = None


@dataclass
class Result:
    stage: str
    check: str
    command: list[str]
    status: str
    exit_code: int
    duration_seconds: float
    log: str


def executable(name: str) -> str | None:
    if name == "python":
        return sys.executable
    if name == "mobsfscan-python":
        return sys.executable if shutil.which("mobsfscan") else None
    if name == "android-gradle":
        wrapper = ROOT / "android" / ("gradlew.bat" if os.name == "nt" else "gradlew")
        return str(wrapper) if wrapper.is_file() else shutil.which("gradle")
    if name == "maven-wrapper":
        wrapper = ROOT / "backend" / ("mvnw.cmd" if os.name == "nt" else "mvnw")
        return str(wrapper) if wrapper.is_file() else None
    return shutil.which(name)


def resolve(command: tuple[str, ...], evidence: Path) -> list[str]:
    head = executable(command[0]) or command[0]
    resolved = []
    for part in command[1:]:
        part = part.replace("{evidence}", str(evidence))
        for key in ("JAVA_BUILD_IMAGE", "JAVA_RUNTIME_IMAGE", "NODE_BUILD_IMAGE", "WEB_RUNTIME_IMAGE", "VITE_API_BASE_URL"):
            part = part.replace(f"{{env:{key}}}", os.environ.get(key, ""))
        resolved.append(part)
    return [head, *resolved]


def configure_android_sdk() -> None:
    if os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT"):
        return
    candidates = [
        Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk",
        Path.home() / "Android" / "Sdk",
    ]
    for candidate in candidates:
        if candidate.is_dir():
            os.environ["ANDROID_HOME"] = str(candidate)
            os.environ["ANDROID_SDK_ROOT"] = str(candidate)
            return


def stages() -> dict[str, list[Check]]:
    py = ("python",)
    return {
        "dependencies": [
            Check("admin locked dependency install", ROOT / "admin-web", ("pnpm", "install", "--frozen-lockfile"), ("node", "pnpm")),
            Check("Playwright Chromium install", ROOT / "admin-web", ("pnpm", "exec", "playwright", "install", "chromium"), ("node", "pnpm")),
        ],
        "source": [
            Check("git whitespace and conflict markers", ROOT, ("git", "diff", "--check"), ("git",)),
            Check("globally versioned Flyway migration checksums", ROOT, py + ("scripts/verify-database-migrations.py",), ("python",)),
            Check("governed dependency versions", ROOT, py + ("tools/dependencies/validate_versions.py",), ("python",)),
            Check("prohibited components", ROOT, py + ("tools/policy/scan_prohibited_components.py", "."), ("python",)),
            Check("requirements traceability", ROOT, py + ("tools/traceability/validate_traceability.py",), ("python",)),
            Check("release gates fail closed", ROOT, py + ("tools/release/validate_release_gates.py",), ("python",)),
            Check("development configuration template", ROOT, py + ("tools/config/validate_config.py", "--environment", "dev", "--file", "config/environments/dev.env.template"), ("python",)),
            Check("staging configuration template", ROOT, py + ("tools/config/validate_config.py", "--environment", "staging", "--file", "config/environments/staging.env.template"), ("python",)),
            Check("production configuration template", ROOT, py + ("tools/config/validate_config.py", "--environment", "production", "--file", "config/environments/production.env.template"), ("python",)),
        ],
        "static": [
            Check("backend compile and static analysis", ROOT / "backend", ("maven-wrapper", "--batch-mode", "--no-transfer-progress", "-DskipTests", "-Djacoco.skip=true", "verify"), ("java", "maven-wrapper")),
            Check("admin typecheck and lint", ROOT / "admin-web", ("pnpm", "run", "lint"), ("node", "pnpm")),
            Check("admin TypeScript compile", ROOT / "admin-web", ("pnpm", "run", "typecheck"), ("node", "pnpm")),
            Check("Android lint, detekt and architecture checks", ROOT / "android", ("android-gradle", "--no-daemon", "lint", "detekt", "buildHealth"), ("java", "android-gradle")),
            Check("Terraform formatting", ROOT, ("terraform", "-chdir=infrastructure/terraform", "fmt", "-check", "-recursive"), ("terraform",)),
        ],
        "unit": [
            Check("Python governance and contract tests", ROOT, py + ("-m", "pytest", "tests", "tools", "-q"), ("python",)),
            Check("backend unit tests", ROOT / "backend", ("maven-wrapper", "--batch-mode", "--no-transfer-progress", "test"), ("java", "maven-wrapper")),
            Check("admin unit and accessibility tests", ROOT / "admin-web", ("pnpm", "run", "test"), ("node", "pnpm")),
            Check("Android unit tests", ROOT / "android", ("android-gradle", "--no-daemon", "test"), ("java", "android-gradle")),
        ],
        "integration": [
            Check("backend disposable PostgreSQL integration tests", ROOT / "backend", ("maven-wrapper", "--batch-mode", "--no-transfer-progress", "-Pdatabase-integration", "test"), ("java", "maven-wrapper", "docker")),
            Check("admin browser integration tests", ROOT / "admin-web", ("pnpm", "run", "build"), ("node", "pnpm")),
            Check("admin Playwright integration tests", ROOT / "admin-web", ("pnpm", "run", "test:e2e"), ("node", "pnpm")),
        ],
        "infrastructure": [
            Check("Terraform module and environment tests", ROOT, ("powershell" if os.name == "nt" else "bash", "-NoProfile", "-File", "scripts/terraform-ci.ps1") if os.name == "nt" else ("bash", "scripts/terraform-ci.sh"), ("terraform", "tflint", "checkov", "opa", "powershell" if os.name == "nt" else "bash")),
        ],
        "security": [
            Check("Semgrep SAST", ROOT, ("semgrep", "scan", "--error", "--severity", "ERROR", "--config", "p/owasp-top-ten", "--config", "p/java", "--config", "p/kotlin", "--config", "p/typescript", "."), ("semgrep",)),
            Check(
                "dependency and licence scan",
                ROOT,
                (
                    "trivy",
                    "fs",
                    "--scanners",
                    "vuln,license",
                    "--skip-dirs",
                    "**/target",
                    "--skip-dirs",
                    "**/build",
                    "--skip-dirs",
                    "**/node_modules",
                    "--skip-dirs",
                    "**/.gradle",
                    "--ignored-licenses",
                    "GPL-2.0-with-classpath-exception,LGPL-2.1-only,LGPL-2.1-or-later",
                    "--exit-code",
                    "1",
                    "--severity",
                    "HIGH,CRITICAL",
                    ".",
                ),
                ("trivy",),
            ),
            Check("repository secret scan", ROOT, ("gitleaks", "git", "--redact", "."), ("gitleaks", "git")),
            Check("IaC security scan", ROOT, ("checkov", "--directory", "infrastructure", "--framework", "terraform,dockerfile,kubernetes,secrets", "--hard-fail-on", "HIGH,CRITICAL"), ("checkov",)),
            Check(
                "Android static security scan",
                ROOT,
                ("mobsfscan-python", "tools/security/run_mobsfscan.py", "android")
                if os.name == "nt"
                else ("mobsfscan", "android"),
                ("mobsfscan",),
            ),
        ],
        "package": [
            Check("backend package", ROOT / "backend", ("maven-wrapper", "--batch-mode", "--no-transfer-progress", "-DskipTests", "package"), ("java", "maven-wrapper")),
            Check("admin production package", ROOT / "admin-web", ("pnpm", "run", "build"), ("node", "pnpm")),
            Check("Android debug package", ROOT / "android", ("android-gradle", "--no-daemon", "assembleDebug"), ("java", "android-gradle")),
            Check("container contract tests", ROOT, py + ("-m", "pytest", "tools/containers", "-q"), ("python",)),
            Check("backend container build", ROOT / "backend", ("docker", "build", "--build-arg", "JAVA_BUILD_IMAGE={env:JAVA_BUILD_IMAGE}", "--build-arg", "JAVA_RUNTIME_IMAGE={env:JAVA_RUNTIME_IMAGE}", "--file", "application/Dockerfile", "--tag", "minduel/backend:local-ci", "."), ("docker",), ("JAVA_BUILD_IMAGE", "JAVA_RUNTIME_IMAGE")),
            Check("admin container build", ROOT, ("docker", "build", "--build-arg", "NODE_BUILD_IMAGE={env:NODE_BUILD_IMAGE}", "--build-arg", "WEB_RUNTIME_IMAGE={env:WEB_RUNTIME_IMAGE}", "--build-arg", "VITE_API_BASE_URL={env:VITE_API_BASE_URL}", "--file", "admin-web/Dockerfile", "--tag", "minduel/admin-web:local-ci", "."), ("docker",), ("NODE_BUILD_IMAGE", "WEB_RUNTIME_IMAGE", "VITE_API_BASE_URL")),
            Check("LiveKit container build", ROOT / "infrastructure/livekit", ("docker", "build", "--tag", "minduel/livekit:local-ci", "."), ("docker",)),
            Check("coturn container build", ROOT / "infrastructure/coturn", ("docker", "build", "--tag", "minduel/coturn:local-ci", "."), ("docker",)),
            Check("backend container vulnerability scan", ROOT, ("trivy", "image", "--ignore-unfixed", "--exit-code", "1", "--severity", "HIGH,CRITICAL", "minduel/backend:local-ci"), ("trivy", "docker")),
            Check("admin container vulnerability scan", ROOT, ("trivy", "image", "--ignore-unfixed", "--exit-code", "1", "--severity", "HIGH,CRITICAL", "minduel/admin-web:local-ci"), ("trivy", "docker")),
            Check("LiveKit container vulnerability scan", ROOT, ("trivy", "image", "--ignore-unfixed", "--exit-code", "1", "--severity", "HIGH,CRITICAL", "minduel/livekit:local-ci"), ("trivy", "docker")),
            Check("coturn container vulnerability scan", ROOT, ("trivy", "image", "--ignore-unfixed", "--exit-code", "1", "--severity", "HIGH,CRITICAL", "minduel/coturn:local-ci"), ("trivy", "docker")),
            Check("backend CycloneDX SBOM", ROOT, ("syft", "minduel/backend:local-ci", "-o", "cyclonedx-json={evidence}/backend.cdx.json"), ("syft", "docker")),
            Check("admin CycloneDX SBOM", ROOT, ("syft", "minduel/admin-web:local-ci", "-o", "cyclonedx-json={evidence}/admin-web.cdx.json"), ("syft", "docker")),
            Check("LiveKit CycloneDX SBOM", ROOT, ("syft", "minduel/livekit:local-ci", "-o", "cyclonedx-json={evidence}/livekit.cdx.json"), ("syft", "docker")),
            Check("coturn CycloneDX SBOM", ROOT, ("syft", "minduel/coturn:local-ci", "-o", "cyclonedx-json={evidence}/coturn.cdx.json"), ("syft", "docker")),
            Check("backend numeric non-root user", ROOT, ("docker", "image", "inspect", "--format", "{{.Config.User}}", "minduel/backend:local-ci"), ("docker",), expected_stdout="65532:65532"),
            Check("admin numeric non-root user", ROOT, ("docker", "image", "inspect", "--format", "{{.Config.User}}", "minduel/admin-web:local-ci"), ("docker",), expected_stdout="101:101"),
            Check("LiveKit numeric non-root user", ROOT, ("docker", "image", "inspect", "--format", "{{.Config.User}}", "minduel/livekit:local-ci"), ("docker",), expected_stdout="65532:65532"),
            Check("coturn numeric non-root user", ROOT, ("docker", "image", "inspect", "--format", "{{.Config.User}}", "minduel/coturn:local-ci"), ("docker",), expected_stdout="65532:65532"),
            Check("backend container structure", ROOT, ("container-structure-test", "test", "--image", "minduel/backend:local-ci", "--config", "tools/containers/structure/backend.yaml"), ("container-structure-test", "docker")),
            Check("admin container structure", ROOT, ("container-structure-test", "test", "--image", "minduel/admin-web:local-ci", "--config", "tools/containers/structure/admin-web.yaml"), ("container-structure-test", "docker")),
            Check("LiveKit container structure", ROOT, ("container-structure-test", "test", "--image", "minduel/livekit:local-ci", "--config", "tools/containers/structure/livekit.yaml"), ("container-structure-test", "docker")),
            Check("coturn container structure", ROOT, ("container-structure-test", "test", "--image", "minduel/coturn:local-ci", "--config", "tools/containers/structure/coturn.yaml"), ("container-structure-test", "docker")),
            Check("backend read-only runtime", ROOT, ("docker", "run", "--rm", "--network", "none", "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m", "--entrypoint", "java", "minduel/backend:local-ci", "-version"), ("docker",)),
            Check("admin read-only runtime", ROOT, ("docker", "run", "--rm", "--network", "none", "--add-host", "backend:127.0.0.1", "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m", "--entrypoint", "nginx", "minduel/admin-web:local-ci", "-t"), ("docker",)),
            Check("LiveKit read-only runtime", ROOT, ("docker", "run", "--rm", "--network", "none", "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m", "minduel/livekit:local-ci", "--version"), ("docker",)),
            Check("coturn read-only runtime", ROOT, ("docker", "run", "--rm", "--network", "none", "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=16m", "minduel/coturn:local-ci", "--version"), ("docker",)),
        ],
    }


PROFILES = {
    "quick": ("dependencies", "source", "unit"),
    "full": ("dependencies", "source", "static", "unit", "integration", "infrastructure", "security", "package"),
}


def main(argv: list[str] | None = None) -> int:
    configure_android_sdk()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--profile", choices=PROFILES, default="full")
    parser.add_argument("--stage", action="append", choices=tuple(stages()))
    parser.add_argument("--list", action="store_true", help="show the resolved plan without executing it")
    parser.add_argument("--continue-on-error", action="store_true", help="run remaining checks while retaining failure status")
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args(argv)

    plan = stages()
    selected = tuple(args.stage) if args.stage else PROFILES[args.profile]
    checks = [(stage, check) for stage in selected for check in plan[stage]]
    missing = sorted({tool for _, check in checks for tool in check.tools if executable(tool) is None})
    missing_environment = sorted({key for _, check in checks for key in check.environment if not os.environ.get(key)})
    if args.list:
        print(json.dumps({"profile": args.profile, "stages": {stage: [check.name for check in plan[stage]] for stage in selected}, "missingTools": missing, "missingEnvironment": missing_environment}, indent=2))
        return 0
    if sys.version_info[:2] != (3, 13):
        print(f"ERROR: Python 3.13 is required; found {sys.version_info.major}.{sys.version_info.minor}", file=sys.stderr)
        return 2
    if missing and not args.continue_on_error:
        print("ERROR: missing required tools: " + ", ".join(missing), file=sys.stderr)
        print("Run with --profile quick or --stage <name> to select a smaller gate.", file=sys.stderr)
        return 2
    if missing_environment and not args.continue_on_error:
        print("ERROR: missing required environment: " + ", ".join(missing_environment), file=sys.stderr)
        return 2

    run_id = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or EVIDENCE_ROOT / run_id).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    results: list[Result] = []
    failed = False
    for index, (stage, check) in enumerate(checks, 1):
        command = resolve(check.command, evidence)
        log_path = evidence / f"{index:02d}-{stage}-{check.name.lower().replace(' ', '-')}.log"
        print(f"[{index}/{len(checks)}] {stage}: {check.name}", flush=True)
        check_missing = sorted(tool for tool in check.tools if executable(tool) is None)
        check_environment = sorted(key for key in check.environment if not os.environ.get(key))
        if check_missing or check_environment:
            reasons = []
            if check_missing:
                reasons.append("missing tools: " + ", ".join(check_missing))
            if check_environment:
                reasons.append("missing environment: " + ", ".join(check_environment))
            log_path.write_text("BLOCKED: " + "; ".join(reasons) + "\n", encoding="utf-8")
            results.append(Result(stage, check.name, command, "BLOCKED", 127, 0.0, str(log_path.relative_to(ROOT))))
            print(f"  BLOCKED -> {log_path}")
            failed = True
            continue
        started = time.monotonic()
        completed = subprocess.run(command, cwd=check.cwd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace", check=False)
        log_path.write_text(completed.stdout, encoding="utf-8")
        exit_code = completed.returncode
        if exit_code == 0 and check.expected_stdout is not None and completed.stdout.strip() != check.expected_stdout:
            exit_code = 1
            with log_path.open("a", encoding="utf-8") as log:
                log.write(f"\nERROR: expected exact output {check.expected_stdout!r}\n")
        elapsed = round(time.monotonic() - started, 3)
        status = "PASS" if exit_code == 0 else "FAIL"
        results.append(Result(stage, check.name, command, status, exit_code, elapsed, str(log_path.relative_to(ROOT))))
        print(f"  {status} ({elapsed:.3f}s) -> {log_path}")
        if exit_code:
            failed = True
            if not args.continue_on_error:
                break

    summary = {
        "schemaVersion": "1.0",
        "runId": run_id,
        "profile": args.profile,
        "selectedStages": list(selected),
        "status": "FAIL" if failed or len(results) != len(checks) else "PASS",
        "startedFromCommit": subprocess.run(["git", "rev-parse", "HEAD"], cwd=ROOT, capture_output=True, text=True, check=False).stdout.strip(),
        "results": [asdict(result) for result in results],
    }
    (evidence / "summary.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"Local CI {summary['status']}; summary: {evidence / 'summary.json'}")
    return 1 if summary["status"] == "FAIL" else 0


if __name__ == "__main__":
    raise SystemExit(main())
