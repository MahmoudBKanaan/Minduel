#!/usr/bin/env python3
"""Run approved ZAP DAST against an explicitly attested staging target only."""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
from pathlib import Path

from validate_dast_target import validate_target

ROOT = Path(__file__).resolve().parents[2]
SAFE_RELEASE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--release-id", required=True)
    parser.add_argument("--target", required=True)
    parser.add_argument("--allowed-host", required=True)
    args = parser.parse_args()
    if not SAFE_RELEASE.fullmatch(args.release_id):
        raise SystemExit("invalid release ID")
    if os.environ.get("MINDUEL_DAST_APPROVED") != "YES":
        raise SystemExit("DAST requires MINDUEL_DAST_APPROVED=YES and an approved test window")
    attestation = validate_target(args.target, {args.allowed_host}, "STAGING")
    evidence = ROOT / "build/evidence" / args.release_id / "security/dast"
    evidence.mkdir(parents=True, exist_ok=False)
    (evidence / "target-attestation.json").write_text(json.dumps(attestation, indent=2) + "\n", encoding="utf-8")
    environment = dict(os.environ)
    environment.update({
        "MINDUEL_STAGING_BASE_URL": args.target.rstrip("/"),
        "MINDUEL_OPENAPI_FILE": str(ROOT / "contracts/openapi/minduel-v1.yaml"),
        "MINDUEL_DAST_EVIDENCE_DIR": str(evidence),
    })
    command = ["zap.sh", "-cmd", "-autorun", str(ROOT / "tests/security/dast/zap-automation.yaml")]
    return subprocess.run(command, cwd=ROOT, env=environment, check=False).returncode


if __name__ == "__main__":
    raise SystemExit(main())
