#!/usr/bin/env python3
"""Appium dual-client random-match (ticket 2195)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "preflight",
    "server_eligibility",
    "join_random_queue",
    "reserve",
    "accept",
    "media_join",
    "four_recommendations",
    "common_vote",
    "battle_start",
]


def main() -> int:
    evidence = Path(os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/random-match/appium"))
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-RANDOM-MATCH",
        "language": "en",
        "clients": 2,
        "steps": STEPS,
        "dry_run": dry,
        "recommendations_expected": 4,
        "recording_enabled": False,
        "server_authority": True,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned random-match appium dual-client (dry_run=1)")
        return 0
    print("live dual Appium random-match requires two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
