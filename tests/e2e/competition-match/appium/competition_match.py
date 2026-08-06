#!/usr/bin/env python3
"""Appium dual-client competition-match (ticket 2197)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "preflight",
    "select_competition",
    "join_exact_queue",
    "reserve",
    "accept",
    "media_join",
    "direct_battle_start",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/competition-match/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-COMPETITION-MATCH",
        "language": "en",
        "clients": 2,
        "steps": STEPS,
        "dry_run": dry,
        "competition_version_id": "SYNTHETIC-COMP-V1",
        "four_option_negotiation": False,
        "recording_enabled": False,
        "server_authority": True,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned competition-match appium dual-client (dry_run=1)")
        return 0
    print("live dual Appium competition-match requires two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
