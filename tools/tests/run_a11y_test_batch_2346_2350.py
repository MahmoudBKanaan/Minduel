#!/usr/bin/env python3
"""
Offline runner / evidence scaffold for tickets 2346–2350 (KB §34 / §8.6).

Executes structural checks that do not require devices. Emits a JSON report under
build/evidence/accessibility/ when --write-evidence is set.

Usage:
  py -3 tools/tests/run_a11y_test_batch_2346_2350.py
  py -3 tools/tests/run_a11y_test_batch_2346_2350.py --write-evidence
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def check_font_scale_matrix() -> dict:
    """2346 — matrix of scales × LTR/RTL exists and layout policy supports them."""
    path = (
        ROOT
        / "android/core-designsystem/src/main/kotlin/com/minduel/core/designsystem/a11y/FontScaleGoldenMatrix.kt"
    )
    text = path.read_text(encoding="utf-8")
    ok = all(x in text for x in ("1.0f", "1.3f", "MAX_FONT_SCALE", "LTR", "RTL", "allCases"))
    return {"ticket": "2346", "ok": ok, "detail": "FontScaleGoldenMatrix contract present"}


def check_keyboard_workflows() -> dict:
    """2347 — admin keyboard workflow catalogue."""
    path = ROOT / "admin-web/src/a11y/keyboardWorkflows.ts"
    text = path.read_text(encoding="utf-8")
    required = [
        "auth-login-mfa",
        "moderation-report-case",
        "privacy-export",
        "privacy-deletion",
        "release-gates",
        "allWorkflowsKeyboardOnly",
    ]
    missing = [r for r in required if r not in text]
    return {
        "ticket": "2347",
        "ok": not missing,
        "detail": "missing=" + ",".join(missing) if missing else "keyboard workflows present",
    }


def check_talkback_journeys() -> dict:
    """2348 — TalkBack journey catalogue."""
    path = (
        ROOT
        / "android/core-designsystem/src/main/kotlin/com/minduel/core/designsystem/a11y/TalkBackJourneyCatalogue.kt"
    )
    text = path.read_text(encoding="utf-8")
    journeys = [
        "FIRST_RUN",
        "ASSESSMENT",
        "QUEUE",
        "BATTLE",
        "REPORT_BLOCK",
        "PRIVACY",
        "DELETION",
    ]
    ok = all(j in text for j in journeys) and "forbiddenPayloadTokens" in text or "mustNotAnnounce" in text
    return {"ticket": "2348", "ok": ok, "detail": "TalkBackJourneyCatalogue present"}


def check_safety_two_actions() -> dict:
    """2349 — safety reachability within two actions."""
    path = (
        ROOT
        / "android/core-designsystem/src/main/kotlin/com/minduel/core/designsystem/a11y/BattleSafetyReachability.kt"
    )
    text = path.read_text(encoding="utf-8")
    ok = "actionsRequired" in text and "MAX_FONT_SCALE" in text and "allWithinTwoActions" in text
    return {"ticket": "2349", "ok": ok, "detail": "BattleSafetyReachability present"}


def check_language_purity() -> dict:
    """2350 — language journey guard + EN/AR string parity sample."""
    guard = (
        ROOT
        / "android/core-designsystem/src/main/kotlin/com/minduel/core/designsystem/locale/LanguageJourneyGuard.kt"
    )
    en = ROOT / "android/core-designsystem/src/main/res/values/strings.xml"
    ar = ROOT / "android/core-designsystem/src/main/res/values-ar/strings.xml"
    en_names = set(re.findall(r'name="([^"]+)"', en.read_text(encoding="utf-8")))
    ar_names = set(re.findall(r'name="([^"]+)"', ar.read_text(encoding="utf-8")))
    parity = en_names == ar_names
    ok = guard.is_file() and parity and "ApprovedCrossLanguageTokens" in guard.read_text(encoding="utf-8")
    return {
        "ticket": "2350",
        "ok": ok,
        "detail": f"string_keys={len(en_names)} parity={parity}",
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--write-evidence", action="store_true")
    args = parser.parse_args()
    results = [
        check_font_scale_matrix(),
        check_keyboard_workflows(),
        check_talkback_journeys(),
        check_safety_two_actions(),
        check_language_purity(),
    ]
    report = {
        "generated_at_utc": datetime.now(timezone.utc).isoformat(),
        "knowledge_base": "2.0 §8.6 §34",
        "results": results,
        "overall_ok": all(r["ok"] for r in results),
        "notes": [
            "Device screenshot golden capture and physical TalkBack remain required for commercial gates.",
            "This runner validates offline contracts and catalogues for tickets 2346–2350.",
        ],
    }
    print(json.dumps(report, indent=2))
    if args.write_evidence:
        out = ROOT / "build/evidence/accessibility/batch-2346-2350.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(f"Wrote {out}", file=sys.stderr)
    return 0 if report["overall_ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
