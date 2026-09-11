#!/usr/bin/env python3
"""Appium dual-client disconnect grace expiry (ticket 2211)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "battle_mid_round",
    "network_loss_beyond_grace",
    "grace_expires",
    "configured_termination",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/disconnect-expiry/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-DISCONNECT-EXPIRY",
        "clients": 2,
        "within_grace": False,
        "grace_expired": True,
        "configured_termination": True,
        "experience_awarded": False,
        "zero_forfeit_experience": True,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned disconnect-expiry appium (dry_run=1)")
        return 0
    print("live dual Appium disconnect-expiry requires fault injection + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
