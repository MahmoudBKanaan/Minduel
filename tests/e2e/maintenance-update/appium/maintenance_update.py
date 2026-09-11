#!/usr/bin/env python3
"""Appium maintenance + minimum protocol routing (ticket 2221)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "splash_session_restore",
    "partial_maintenance",
    "clear_maintenance",
    "below_minimum_protocol",
    "minimum_protocol_ok",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/maintenance-update/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-MAINTENANCE-UPDATE",
        "clients": 1,
        "steps": STEPS,
        "partial_maintenance": True,
        "minimum_protocol_enforced": True,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned maintenance-update appium (dry_run=1)")
        return 0
    print("live Appium maintenance-update not auto-started without device farm", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
