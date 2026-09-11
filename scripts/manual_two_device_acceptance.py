#!/usr/bin/env python3
"""Install the exact local-build APK on two devices and record the human acceptance checklist."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[1]
CONFIRMATION = "RUN MINDUEL TWO DEVICE ACCEPTANCE"
CHECKS = (
    "Both participants authenticate and complete onboarding plus assessment",
    "Both participants discover/select a competition, queue, match and accept",
    "Both participants hear remote encrypted LiveKit audio and publish no video",
    "The ten-round battle completes with concealed scoring and correct result/progression",
    "Fair/Unfair, mute, leave, report and block work authoritatively",
    "Control and media reconnect after an interruption within the grace window",
)


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm", required=True)
    parser.add_argument("--serial", action="append", default=[])
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args()
    if args.confirm != CONFIRMATION:
        parser.error("confirmation did not match; no APK was installed")
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build/evidence/manual-two-device" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    artifact_manifest = ROOT / "build/local-build/artifacts.json"
    result = {"schemaVersion": "1.0", "startedAt": datetime.now(timezone.utc).isoformat(), "checks": []}
    try:
        build = json.loads(artifact_manifest.read_text(encoding="utf-8"))
        apk_record = next(item for item in build["artifacts"] if item["path"].endswith(".apk"))
        apk = ROOT / apk_record["path"]
        if sha256(apk) != apk_record["sha256"]:
            raise RuntimeError("APK differs from the artifact produced by local-build")
        devices_output = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=True).stdout
        states = {fields[0]: fields[1] for line in devices_output.splitlines()[1:] if len(fields := line.split()) >= 2}
        serials = args.serial or sorted(serial for serial, state in states.items() if state == "device")
        if len(serials) != 2 or any(states.get(serial) != "device" for serial in serials):
            raise RuntimeError(f"exactly two authorized devices are required; observed {serials}")
        for serial in serials:
            subprocess.run(["adb", "-s", serial, "install", "-r", "-t", str(apk)], check=True)
        result.update({"artifactManifest": str(artifact_manifest), "apkSha256": apk_record["sha256"], "devices": serials})
        if not sys.stdin.isatty():
            raise RuntimeError("manual acceptance requires an interactive operator to observe and attest every check")
        for check in CHECKS:
            answer = input(f"PASS only after observing on both devices: {check}\nType PASS or FAIL: ").strip().upper()
            result["checks"].append({"check": check, "result": answer})
        passed = all(item["result"] == "PASS" for item in result["checks"])
        result["result"] = "PASS" if passed else "FAIL"
    except Exception as error:
        result.update({"result": "NOT_RUN", "limitation": str(error)})
    result["finishedAt"] = datetime.now(timezone.utc).isoformat()
    (evidence / "manifest.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(evidence)
    return 0 if result["result"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
