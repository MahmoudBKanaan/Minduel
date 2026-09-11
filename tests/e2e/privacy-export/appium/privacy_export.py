#!/usr/bin/env python3
"""Appium privacy export lifecycle (ticket 2215)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "privacy_settings",
    "request_export",
    "build_export",
    "download_export",
    "expire_export",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/privacy-export/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-PRIVACY-EXPORT",
        "clients": 1,
        "steps": STEPS,
        "call_recordings_in_export": False,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned privacy-export appium (dry_run=1)")
        return 0
    print("live Appium privacy-export not auto-started without device farm", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
