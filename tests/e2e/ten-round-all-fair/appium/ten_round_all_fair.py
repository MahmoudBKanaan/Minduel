#!/usr/bin/env python3
"""Appium dual-client ten-round all-fair (ticket 2199)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

PER_ROUND = [
    "first_answers",
    "listener_score",
    "second_answers",
    "second_score",
    "lock_reveal",
    "both_fair",
    "discussion",
    "both_ready",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/ten-round-all-fair/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-TEN-ROUND-ALL-FAIR",
        "language": "en",
        "clients": 2,
        "rounds": 10,
        "per_round": PER_ROUND,
        "fairness": "all_fair",
        "strikes": 0,
        "result": "ordinary_winner",
        "dry_run": dry,
        "recording_enabled": False,
        "score_reveal_before_lock": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned ten-round-all-fair appium (dry_run=1)")
        return 0
    print("live dual Appium ten-round requires active battle + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
