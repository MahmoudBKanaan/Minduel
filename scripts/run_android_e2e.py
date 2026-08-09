#!/usr/bin/env python3
"""Install one debuggable APK on two ADB targets and drive live local E2E with Maestro."""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from pathlib import Path

from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_APK = ROOT / "android/app/build/outputs/apk/productionStandardLayout/localReview/app-production-standardLayout-localReview.apk"
DEFAULT_APP_ID = "com.minduel.review"
SCENARIOS = {
    "first-run-en": ROOT / "tests/e2e/first-run-en/maestro",
    "competition-match": ROOT / "tests/e2e/competition-match/maestro",
    "random-match": ROOT / "tests/e2e/random-match/maestro",
    "ten-round-all-fair": ROOT / "tests/e2e/ten-round-all-fair/maestro",
}
TOKEN_PATTERN = re.compile(r"[?&]token=([^&\s]+)")
REDACTIONS = (
    (re.compile(r"(?i)(token=)[^&\s]+"), r"\1[REDACTED]"),
    (re.compile(r"(?i)(MAGIC_LINK_TOKEN=)\S+"), r"\1[REDACTED]"),
    (re.compile(r"eyJ[A-Za-z0-9._-]+"), "[REDACTED_JWT]"),
)


@dataclass(frozen=True)
class FlowResult:
    client: str
    serial: str
    flow: str
    exit_code: int
    log: str


def redact(value: str) -> str:
    for pattern, replacement in REDACTIONS:
        value = pattern.sub(replacement, value)
    return value


def run(command: list[str], *, timeout: int = 120, env: dict[str, str] | None = None) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, cwd=ROOT, env=env, text=True, capture_output=True, timeout=timeout, check=False)


def require_tool(name: str) -> str:
    executable = shutil.which(name)
    if not executable and name == "adb":
        sdk_roots = [
            os.environ.get("ANDROID_HOME"),
            os.environ.get("ANDROID_SDK_ROOT"),
            str(Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk"),
        ]
        for sdk_root in filter(None, sdk_roots):
            candidate = Path(sdk_root) / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb")
            if candidate.is_file():
                executable = str(candidate)
                break
    if not executable and name == "maestro":
        for candidate in (
            Path.home() / ".maestro" / "bin" / ("maestro.bat" if os.name == "nt" else "maestro"),
            Path.home() / ".maestro" / "bin" / "maestro",
        ):
            if candidate.is_file():
                executable = str(candidate)
                break
    if not executable:
        raise RuntimeError(f"{name} is required on PATH")
    return executable


def connected_devices(adb: str, requested: list[str]) -> list[str]:
    result = run([adb, "devices"], timeout=20)
    if result.returncode != 0:
        raise RuntimeError("adb devices failed: " + redact(result.stderr))
    states: dict[str, str] = {}
    for line in result.stdout.splitlines()[1:]:
        fields = line.split()
        if len(fields) >= 2:
            states[fields[0]] = fields[1]
    selected = requested or sorted(serial for serial, state in states.items() if state == "device")
    if len(selected) != 2:
        raise RuntimeError(f"exactly two authorized ADB targets are required; found {selected}")
    unavailable = [serial for serial in selected if states.get(serial) != "device"]
    if unavailable:
        raise RuntimeError(f"ADB targets are missing/offline/unauthorized: {unavailable}")
    return selected


def install_debug_apk(adb: str, serial: str, apk: Path, app_id: str) -> None:
    installed = run([adb, "-s", serial, "install", "-r", "-t", str(apk)], timeout=300)
    if installed.returncode != 0 or "Success" not in installed.stdout:
        raise RuntimeError(f"APK installation failed on {serial}: {redact(installed.stdout + installed.stderr)}")
    package = run([adb, "-s", serial, "shell", "dumpsys", "package", app_id], timeout=30)
    if package.returncode != 0 or not re.search(r"\bDEBUGGABLE\b", package.stdout):
        raise RuntimeError(f"{app_id} on {serial} is not marked DEBUGGABLE")
    run([adb, "-s", serial, "shell", "pm", "grant", app_id, "android.permission.RECORD_AUDIO"], timeout=20)


def maestro_flow(
    maestro: str,
    serial: str,
    client: str,
    flow: Path,
    evidence: Path,
    app_id: str,
    variables: dict[str, str] | None = None,
) -> FlowResult:
    output = evidence / client / flow.stem
    output.mkdir(parents=True, exist_ok=True)
    command = [maestro, f"--device={serial}", "test", "--test-output-dir", str(output)]
    all_variables = {"APP_ID": app_id, "CLIENT_LABEL": client, **(variables or {})}
    for name, value in all_variables.items():
        command.extend(["-e", f"{name}={value}"])
    command.append(str(flow))
    completed = run(command, timeout=1800)
    log_path = output / "maestro.log"
    log_path.write_text(redact(completed.stdout + completed.stderr), encoding="utf-8")
    return FlowResult(client, serial, flow.name, completed.returncode, str(log_path))


def message_text(message: dict[str, object]) -> str:
    return "\n".join(str(message.get(key) or "") for key in ("Text", "HTML", "Snippet", "Subject"))


def wait_for_magic_link(email: str, timeout: int = 60) -> str:
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            with urllib.request.urlopen("http://127.0.0.1:8025/api/v1/messages?limit=50", timeout=5) as response:
                listing = json.loads(response.read().decode("utf-8"))
            for summary in listing.get("messages", []):
                recipients = json.dumps(summary.get("To") or summary.get("to") or [])
                if email.lower() not in recipients.lower():
                    continue
                message_id = summary.get("ID") or summary.get("id")
                with urllib.request.urlopen(f"http://127.0.0.1:8025/api/v1/message/{message_id}", timeout=5) as response:
                    detail = json.loads(response.read().decode("utf-8"))
                match = TOKEN_PATTERN.search(message_text(detail))
                if match:
                    from urllib.parse import unquote
                    return unquote(match.group(1))
        except (OSError, urllib.error.URLError, json.JSONDecodeError):
            pass
        time.sleep(1)
    raise RuntimeError(f"no local Mailpit magic link arrived for synthetic address {email}")


def run_pair(maestro: str, serials: list[str], flows: list[Path], evidence: Path, app_id: str) -> list[FlowResult]:
    if len(flows) != 2:
        raise RuntimeError("a two-client scenario must declare exactly two Maestro flows")
    with ThreadPoolExecutor(max_workers=2) as executor:
        futures = [
            executor.submit(maestro_flow, maestro, serials[index], f"client-{'ab'[index]}", flow, evidence, app_id)
            for index, flow in enumerate(flows)
        ]
        return [future.result() for future in futures]


def execute_scenario(name: str, maestro: str, serials: list[str], evidence: Path, app_id: str) -> list[FlowResult]:
    directory = SCENARIOS[name]
    if name == "first-run-en":
        stamp = int(time.time())
        identities = [
            (f"minduel-e2e-{stamp}-{label}@example.invalid", f"E2E{stamp % 1_000_000:06d}{label.upper()}")
            for label in ("a", "b")
        ]
        with ThreadPoolExecutor(max_workers=2) as executor:
            futures = [
                executor.submit(
                    maestro_flow,
                    maestro,
                    serials[index],
                    f"client-{'ab'[index]}",
                    directory / "first-run-en-request-link.yaml",
                    evidence,
                    app_id,
                    {"E2E_EMAIL": identities[index][0], "E2E_ALIAS": identities[index][1]},
                )
                for index in range(2)
            ]
            requests = [future.result() for future in futures]
        if any(result.exit_code != 0 for result in requests):
            return requests
        tokens = [wait_for_magic_link(email) for email, _ in identities]
        with ThreadPoolExecutor(max_workers=2) as executor:
            futures = [
                executor.submit(
                    maestro_flow,
                    maestro,
                    serials[index],
                    f"client-{'ab'[index]}",
                    directory / "first-run-en-complete.yaml",
                    evidence,
                    app_id,
                    {"E2E_MAGIC_LINK_TOKEN": tokens[index], "E2E_ALIAS": identities[index][1]},
                )
                for index in range(2)
            ]
            completes = [future.result() for future in futures]
        return requests + completes
    flows = sorted(SCENARIOS[name].glob(f"{name}-client-?.yaml"))
    return run_pair(maestro, serials, flows, evidence, app_id)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scenario", action="append", choices=sorted(SCENARIOS), required=True)
    parser.add_argument("--serial", action="append", default=[], help="exactly two ADB serials; auto-detected when omitted")
    parser.add_argument("--apk", type=Path, default=DEFAULT_APK)
    parser.add_argument("--app-id", default=DEFAULT_APP_ID)
    parser.add_argument("--build", action="store_true", help="build the localReview APK before installing it")
    parser.add_argument("--evidence-dir", type=Path, default=None)
    arguments = parser.parse_args(argv)
    evidence = (arguments.evidence_dir or ROOT / "build/evidence/android-e2e" / datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    manifest: dict[str, object] = {"schemaVersion": "1.0", "dryRun": False, "results": [], "status": "FAIL"}
    serials: list[str] = []
    try:
        adb = require_tool("adb")
        maestro = require_tool("maestro")
        if arguments.build:
            wrapper = ROOT / "android" / ("gradlew.bat" if os.name == "nt" else "gradlew")
            build_environment = os.environ.copy()
            if not build_environment.get("ANDROID_HOME") and not build_environment.get("ANDROID_SDK_ROOT"):
                discovered_sdk = Path(adb).resolve().parents[1]
                build_environment["ANDROID_HOME"] = str(discovered_sdk)
            built = run(
                [str(wrapper), ":app:assembleProductionStandardLayoutLocalReview"],
                timeout=1800,
                env=build_environment,
            )
            (evidence / "android-build.log").write_text(redact(built.stdout + built.stderr), encoding="utf-8")
            if built.returncode != 0:
                raise RuntimeError("localReview APK build failed; see android-build.log")
        if not arguments.apk.is_file():
            raise RuntimeError(f"debug APK not found: {arguments.apk}")
        if "localReview" not in str(arguments.apk) and "debug" not in arguments.apk.name.lower():
            raise RuntimeError("APK path must identify a debug/localReview build")
        serials = connected_devices(adb, arguments.serial)
        for serial in serials:
            install_debug_apk(adb, serial, arguments.apk.resolve(), arguments.app_id)
        manifest.update({"apk": str(arguments.apk.resolve()), "appId": arguments.app_id, "devices": serials})
        results: list[FlowResult] = []
        for scenario in arguments.scenario:
            results.extend(execute_scenario(scenario, maestro, serials, evidence / scenario, arguments.app_id))
        manifest["results"] = [asdict(result) for result in results]
        manifest["status"] = "PASS" if results and all(result.exit_code == 0 for result in results) else "FAIL"
    except Exception as exception:
        manifest["error"] = redact(str(exception))
    finally:
        (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        if manifest["status"] != "PASS":
            collect_failure_bundle(evidence, "android-e2e", serials=serials or arguments.serial, device_expected=True)
    print(f"Evidence: {evidence}")
    print(f"Android E2E: {manifest['status']}")
    if manifest.get("error"):
        print(manifest["error"], file=sys.stderr)
    return 0 if manifest["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
