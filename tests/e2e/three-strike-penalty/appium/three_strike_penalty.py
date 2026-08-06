#!/usr/bin/env python3
"""Appium dual-client three-strike penalty (ticket 2201)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "battle_start",
    "three_unfair_against_scorer",
    "complete_remaining_rounds",
    "result_penalty",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/three-strike-penalty/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-THREE-STRIKE-PENALTY",
        "clients": 2,
        "unfair_count": 3,
        "strike_penalty": 10,
        "automatic_loss": False,
        "strikes_hidden_during_battle": True,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned three-strike-penalty appium (dry_run=1)")
        return 0
    print("live dual Appium three-strike requires active battle + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
