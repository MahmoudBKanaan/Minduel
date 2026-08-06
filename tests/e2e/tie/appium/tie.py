#!/usr/bin/env python3
"""Appium dual-client tie (ticket 2207)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = ["battle_start", "equal_scores_all_fair", "result_tie"]


def main() -> int:
    evidence = Path(os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/tie/appium"))
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-TIE",
        "clients": 2,
        "result": "tie",
        "experience_awarded": False,
        "automatic_loss": False,
        "equal_adjusted_scores": True,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned tie appium (dry_run=1)")
        return 0
    print("live dual Appium tie requires active battle + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
