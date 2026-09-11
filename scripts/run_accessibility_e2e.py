#!/usr/bin/env python3
"""Build, run, and collect device accessibility/localisation evidence for checklist 321."""
from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
ANDROID = ROOT / "android"
APP_ID = "com.minduel.review"
TEST_RUNNER = f"{APP_ID}.test/androidx.test.runner.AndroidJUnitRunner"
TEST_CLASS = "com.minduel.app.Phase9CriticalScreensUiTest"
DEVICE_EVIDENCE = "files/accessibility-evidence"
REQUIRED = (
    "english",
    "arabic-rtl",
    "talkback-semantics",
    "large-text",
    "contrast",
    "reduced-motion",
    "offline",
    "error-state",
)


def run(command: list[str], *, cwd: Path | None = None, timeout: int = 1800) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, cwd=cwd, text=True, capture_output=True, timeout=timeout, check=False)


def require_success(result: subprocess.CompletedProcess[str], label: str) -> None:
    if result.returncode:
        raise RuntimeError(f"{label} failed ({result.returncode})\n{result.stdout}\n{result.stderr}")


def connected_serial(adb: str, requested: str | None) -> str:
    result = run([adb, "devices"])
    require_success(result, "adb devices")
    devices = [line.split()[0] for line in result.stdout.splitlines() if line.strip().endswith("\tdevice")]
    if requested:
        if requested not in devices:
            raise RuntimeError(f"ADB device {requested!r} is not connected and authorized")
        return requested
    if not devices:
        raise RuntimeError("no authorized ADB device is connected")
    # A single device is sufficient for this evidence set. Full journey acceptance still uses two.
    return sorted(devices)[0]


def one_apk(pattern: str, label: str) -> Path:
    matches = sorted(ANDROID.glob(pattern), key=lambda path: path.stat().st_mtime, reverse=True)
    if not matches:
        raise RuntimeError(f"could not find {label}; expected Android output matching {pattern}")
    return matches[0]


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", help="ADB serial; required only when more than one device is attached")
    parser.add_argument("--skip-build", action="store_true", help="reuse existing APK outputs")
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args(argv)

    adb = shutil.which("adb")
    if not adb:
        raise RuntimeError("adb is not on PATH; install Android SDK platform-tools")
    serial = connected_serial(adb, args.serial)
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build" / "evidence" / "accessibility" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)

    def checked(result: subprocess.CompletedProcess[str], label: str) -> None:
        if result.returncode:
            collect_failure_bundle(evidence, "accessibility-e2e", serials=[serial], device_expected=True)
        require_success(result, label)

    if not args.skip_build:
        gradlew = str(ANDROID / ("gradlew.bat" if sys.platform == "win32" else "gradlew"))
        result = run(
            [
                gradlew,
                ":app:assembleProductionStandardLayoutLocalReview",
                ":app:assembleProductionStandardLayoutLocalReviewAndroidTest",
            ],
            cwd=ANDROID,
        )
        (evidence / "gradle.log").write_text(result.stdout + result.stderr, encoding="utf-8")
        checked(result, "Android accessibility build")

    app_apk = one_apk("app/build/outputs/apk/productionStandardLayout/localReview/*.apk", "application APK")
    test_apk = one_apk("app/build/outputs/apk/androidTest/productionStandardLayout/localReview/*.apk", "test APK")
    for apk in (app_apk, test_apk):
        checked(run([adb, "-s", serial, "install", "-r", "-t", str(apk)]), f"install {apk.name}")

    # Exact package-owned path; run-as is available because localReview is debuggable.
    run([adb, "-s", serial, "shell", "run-as", APP_ID, "rm", "-rf", DEVICE_EVIDENCE], timeout=30)
    instrument = run(
        [adb, "-s", serial, "shell", "am", "instrument", "-w", "-r", "-e", "class", TEST_CLASS, TEST_RUNNER],
        timeout=1200,
    )
    (evidence / "instrumentation.log").write_text(instrument.stdout + instrument.stderr, encoding="utf-8")
    checked(instrument, "device accessibility instrumentation")
    device = evidence / "device"
    device.mkdir()
    missing = []
    for name in REQUIRED:
        for suffix in (".png", ".semantics.txt"):
            file_name = f"{name}{suffix}"
            pulled = subprocess.run(
                [adb, "-s", serial, "exec-out", "run-as", APP_ID, "cat", f"{DEVICE_EVIDENCE}/{file_name}"],
                capture_output=True,
                timeout=30,
                check=False,
            )
            if pulled.returncode or not pulled.stdout:
                missing.append(file_name)
            else:
                (device / file_name).write_bytes(pulled.stdout)
    contrast_report = device / "contrast-ratios.txt"
    pulled = subprocess.run(
        [adb, "-s", serial, "exec-out", "run-as", APP_ID, "cat", f"{DEVICE_EVIDENCE}/{contrast_report.name}"],
        capture_output=True,
        timeout=30,
        check=False,
    )
    if pulled.returncode or not pulled.stdout:
        missing.append(contrast_report.name)
    else:
        contrast_report.write_bytes(pulled.stdout)
    if missing:
        collect_failure_bundle(evidence, "accessibility-e2e", serials=[serial], device_expected=True)
        raise RuntimeError(f"instrumentation passed but evidence is incomplete: {missing}")

    manifest = {
        "checklist": 321,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "deviceSerial": serial,
        "applicationId": APP_ID,
        "applicationApk": str(app_apk),
        "testApk": str(test_apk),
        "states": list(REQUIRED),
        "evidenceDirectory": str(evidence),
        "result": "PASS",
    }
    (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(manifest, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
