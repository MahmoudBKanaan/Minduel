#!/usr/bin/env python3
"""Appium dual-client moderation appeal path (ticket 2219)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "report",
    "moderator_action",
    "user_notice",
    "appeal",
    "independent_decision",
]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/moderation-appeal/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-MODERATION-APPEAL",
        "clients": 2,
        "steps": STEPS,
        "independent_decision": True,
        "audio_evidence": False,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned moderation-appeal appium (dry_run=1)")
        return 0
    print("live dual Appium moderation-appeal requires devices + admin", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
