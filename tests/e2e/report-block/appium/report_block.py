#!/usr/bin/env python3
"""Appium dual-client report + block (ticket 2213)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "live_or_post_match_context",
    "leave_for_safety",
    "report",
    "block",
    "no_future_match",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/report-block/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-REPORT-BLOCK",
        "clients": 2,
        "reporter": "client-a",
        "target": "client-b",
        "left_for_safety": True,
        "report_created": True,
        "block_immediate": True,
        "future_match_prevented": True,
        "audio_evidence": False,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned report-block appium (dry_run=1)")
        return 0
    print("live dual Appium report-block requires two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
