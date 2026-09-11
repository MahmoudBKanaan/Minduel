#!/usr/bin/env python3
"""Run real two-device safety and privacy acceptance flows without dry-run hooks."""
from __future__ import annotations

import argparse
from dataclasses import asdict
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import sys

import run_android_e2e as android
from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_EVIDENCE = ROOT / "build" / "evidence" / "phase-13"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", action="append", default=[])
    parser.add_argument("--apk", type=Path, default=android.DEFAULT_APK)
    parser.add_argument("--app-id", default=android.DEFAULT_APP_ID)
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args(argv)
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or DEFAULT_EVIDENCE / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    manifest: dict[str, object] = {"schemaVersion": "1.0", "dryRun": False, "status": "FAIL", "results": []}
    try:
        adb = android.require_tool("adb")
        maestro = android.require_tool("maestro")
        serials = android.connected_devices(adb, args.serial)
        if not args.apk.is_file():
            raise RuntimeError(f"debug APK not found: {args.apk}")
        for serial in serials:
            android.install_debug_apk(adb, serial, args.apk.resolve(), args.app_id)

        results: list[android.FlowResult] = []
        results.extend(android.execute_scenario("competition-match", maestro, serials, evidence / "leave-setup", args.app_id))
        results.extend(android.run_pair(
            maestro,
            serials,
            [
                ROOT / "tests/e2e/report-block/maestro/leave-client-a.yaml",
                ROOT / "tests/e2e/report-block/maestro/emergency-exit-client-a.yaml",
            ],
            evidence / "leave-emergency",
            args.app_id,
        ))
        results.extend(android.execute_scenario("competition-match", maestro, serials, evidence / "report-setup", args.app_id))
        results.extend(android.run_pair(
            maestro,
            serials,
            [
                ROOT / "tests/e2e/report-block/maestro/report-block-client-a.yaml",
                ROOT / "tests/e2e/report-block/maestro/report-block-client-b.yaml",
            ],
            evidence / "report-block",
            args.app_id,
        ))
        results.extend(android.run_pair(
            maestro,
            serials,
            [
                ROOT / "tests/e2e/report-block/maestro/future-exclusion-client-a.yaml",
                ROOT / "tests/e2e/report-block/maestro/future-exclusion-client-b.yaml",
            ],
            evidence / "future-exclusion",
            args.app_id,
        ))
        results.append(android.maestro_flow(
            maestro, serials[0], "client-a",
            ROOT / "tests/e2e/privacy-export/maestro/privacy-export.yaml",
            evidence / "privacy-export", args.app_id,
        ))
        results.append(android.maestro_flow(
            maestro, serials[1], "client-b",
            ROOT / "tests/e2e/account-deletion/maestro/account-deletion.yaml",
            evidence / "account-deletion", args.app_id,
        ))
        manifest.update({
            "apk": str(args.apk.resolve()),
            "devices": serials,
            "results": [asdict(result) for result in results],
            "status": "PASS" if results and all(result.exit_code == 0 for result in results) else "FAIL",
        })
    except Exception as exception:
        manifest["error"] = android.redact(str(exception))
    finally:
        (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        if manifest["status"] != "PASS":
            collect_failure_bundle(evidence, "safety-privacy-e2e", serials=args.serial, device_expected=True)
    print(f"Evidence: {evidence}")
    print(f"Safety/privacy device E2E: {manifest['status']}")
    if manifest.get("error"):
        print(manifest["error"], file=sys.stderr)
    return 0 if manifest["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
