#!/usr/bin/env python3
"""Appium dual-client five-strike automatic loss (ticket 2203)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "battle_start",
    "five_unfair_against_scorer",
    "continue_all_ten_rounds",
    "result_auto_loss",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/five-strike-loss/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-FIVE-STRIKE-LOSS",
        "clients": 2,
        "unfair_count": 5,
        "automatic_loss": True,
        "battle_continues_ten_rounds": True,
        "other_wins_regardless_of_score": True,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned five-strike-loss appium (dry_run=1)")
        return 0
    print("live dual Appium five-strike requires active battle + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
