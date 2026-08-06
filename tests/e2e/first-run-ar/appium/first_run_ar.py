#!/usr/bin/env python3
"""Appium driver script: first-run AR RTL (ticket 2193)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "splash",
    "language_ar",
    "onboarding",
    "policies",
    "auth",
    "alias_avatar",
    "assessment_intro",
    "assessment_100",
    "vector_summary",
    "home",
]


def main() -> int:
    evidence = Path(os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/first-run-ar/appium"))
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-FIRST-RUN-AR",
        "language": "ar",
        "rtl": True,
        "item_count": 100,
        "steps": STEPS,
        "dry_run": dry,
        "locale": "ar",
        "layout_direction": "rtl",
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned first-run-ar appium (dry_run=1)")
        return 0
    print("live Appium first-run-ar not auto-started without device farm wiring", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
