#!/usr/bin/env python3
"""Appium dual-client double disqualification (ticket 2205)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "battle_start",
    "mutual_five_strikes",
    "continue_all_ten_rounds",
    "result_double_dq",
]


def main() -> int:
    evidence = Path(
        os.environ.get(
            "MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/double-disqualification/appium"
        )
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-DOUBLE-DISQUALIFICATION",
        "clients": 2,
        "unfair_each": 5,
        "result": "double_disqualification",
        "experience_awarded": False,
        "winner": None,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned double-disqualification appium (dry_run=1)")
        return 0
    print("live dual Appium double-DQ requires active battle + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
