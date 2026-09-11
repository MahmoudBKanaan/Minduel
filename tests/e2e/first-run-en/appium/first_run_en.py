#!/usr/bin/env python3
"""Appium driver script: first-run EN (ticket 2191).

Requires Appium server + Android device/emulator and a staging-signed APK.
Default invocation from the catalogue runner uses dry_run and does not start Appium.
"""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = [
    "splash",
    "language_en",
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
    evidence = Path(os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/first-run-en/appium"))
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-FIRST-RUN-EN",
        "language": "en",
        "item_count": 100,
        "steps": STEPS,
        "dry_run": dry,
        "capabilities": {
            "platformName": "Android",
            "appPackage": "com.minduel.app",
            "automationName": "UiAutomator2",
            "noReset": False,
        },
        "sensitive_capture": False,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned first-run-en appium (dry_run=1)")
        return 0
    # Live path would construct webdriver.Remote and walk STEPS.
    print("live Appium first-run-en not auto-started without device farm wiring", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
