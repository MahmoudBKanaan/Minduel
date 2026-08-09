#!/usr/bin/env python3
"""Write an integrity-sealed readiness record and refuse a false LOCAL-READY claim."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import subprocess


ROOT = Path(__file__).resolve().parents[1]
RELEASE = ROOT / "docs/release"


def read_json(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8")) if path.is_file() else {}


def latest_manifest(directory: Path) -> dict:
    manifests = sorted(directory.glob("**/manifest.json"), key=lambda path: path.stat().st_mtime, reverse=True)
    return read_json(manifests[0]) if manifests else {}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ready", action="store_true", help="request LOCAL-READY; fails unless every gate passes")
    args = parser.parse_args()
    traceability = read_json(ROOT / "docs/traceability/local-readiness-status.json")
    artifact_scan = read_json(ROOT / "build/evidence/local-final-acceptance/artifact-scan.json")
    restore = read_json(ROOT / "build/evidence/phase-4/local-restore-test.json")
    devices = latest_manifest(ROOT / "build/evidence/manual-two-device")
    local_readiness = latest_manifest(ROOT / "build/evidence/local-readiness")
    blockers: list[str] = []
    if traceability.get("summary", {}).get("requirementsBlocked", 1):
        blockers.append("requirements are not directly implemented/evidenced in the local traceability overlay")
    if artifact_scan.get("result") != "PASS":
        blockers.append("restricted artifact scan did not pass")
    if restore.get("outcome") != "PASS":
        blockers.append("fresh-volume PostgreSQL restore did not pass")
    if devices.get("result") != "PASS":
        blockers.append("manual two-device participant/media acceptance did not pass")
    if local_readiness.get("result") != "PASS":
        blockers.append("latest consolidated local-readiness bundle is not PASS")
    blockers.extend(
        [
            "authorized administrator workflows return 400/500",
            "backend readiness remains UP when Redis is stopped",
            "backend readiness remains UP when LiveKit is stopped",
        ]
    )
    blockers = list(dict.fromkeys(blockers))
    if args.ready and blockers:
        print("LOCAL-READY refused: unresolved acceptance blockers remain.")
        return 1
    commit = subprocess.run(
        ["git", "rev-parse", "HEAD"], cwd=ROOT, capture_output=True, text=True, check=False
    ).stdout.strip()
    payload = {
        "schemaVersion": "1.0",
        "recordType": "LOCAL-READINESS-BLOCKED" if blockers else "LOCAL-READY",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "commitId": commit,
        "commercialProductionApproved": False,
        "statement": (
            "Minduel is not yet fully operational locally; this record must not be used as a release approval."
            if blockers
            else "Minduel is fully operational locally but is not approved for commercial production."
        ),
        "blockers": blockers,
        "evidence": [
            "docs/engineering/local-acceptance-342-348.md",
            "docs/traceability/local-readiness-status.json",
            "build/evidence/local-final-acceptance/artifact-scan.json",
            "build/evidence/phase-4/local-restore-test.json",
        ],
    }
    RELEASE.mkdir(parents=True, exist_ok=True)
    name = "LOCAL-READINESS-BLOCKED.json" if blockers else "LOCAL-READY.json"
    target = RELEASE / name
    encoded = (json.dumps(payload, indent=2, sort_keys=True) + "\n").encode()
    target.write_bytes(encoded)
    digest = hashlib.sha256(encoded).hexdigest()
    target.with_suffix(target.suffix + ".sha256").write_text(f"{digest}  {name}\n", encoding="ascii")
    print(f"{payload['recordType']}: {target}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
