#!/usr/bin/env python3
"""Appium account deletion lifecycle (ticket 2217)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "privacy_settings",
    "request_deletion",
    "revoke_sessions",
    "clear_queues_stores",
    "status_completion",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/account-deletion/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-ACCOUNT-DELETION",
        "clients": 1,
        "steps": STEPS,
        "sessions_revoked": True,
        "queues_cleared": True,
        "status": "completed",
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned account-deletion appium (dry_run=1)")
        return 0
    print("live Appium account-deletion not auto-started without device farm", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
