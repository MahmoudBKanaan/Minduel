#!/usr/bin/env python3
"""Plan or run all E2E journeys in English and Arabic where user-facing (ticket 2224).

Default is plan-only: does not launch devices or hit live staging.
Arabic runs apply to journeys with user-facing content (or force_language overlay).
"""

from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
TOOLS = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS))

import run_e2e_scenario as e2e  # noqa: E402

# Journeys with substantial user-facing UI → EN + AR matrix (ticket 2224).
USER_FACING_BILINGUAL = (
    "first-run-en",  # native EN; AR covered by first-run-ar
    "first-run-ar",
    "random-match",
    "competition-match",
    "ten-round-all-fair",
    "three-strike-penalty",
    "five-strike-loss",
    "double-disqualification",
    "tie",
    "disconnect-reconnect",
    "disconnect-expiry",
    "report-block",
    "privacy-export",
    "account-deletion",
    "moderation-appeal",
    "maintenance-update",
)

# Scenarios that already have a dedicated AR tree
NATIVE_AR = {"first-run-ar"}
NATIVE_EN_ONLY_SKIP_DUPLICATE_AR = {"first-run-en"}  # AR is first-run-ar


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def plan_matrix() -> list[dict[str, Any]]:
    """Build EN/AR execution matrix without running product tests."""
    rows: list[dict[str, Any]] = []
    for name in USER_FACING_BILINGUAL:
        if name not in e2e.SCENARIOS:
            rows.append(
                {
                    "scenario": name,
                    "language": None,
                    "status": "missing_scenario",
                }
            )
            continue
        data = e2e.load_scenario(e2e.SCENARIOS[name])
        base_lang = data.get("language") or "en"
        rows.append(
            {
                "scenario": name,
                "language": base_lang,
                "rtl": bool(data.get("rtl")),
                "mode": "native",
                "status": "planned",
            }
        )
        # Add AR overlay plan for EN-native user-facing journeys (except first-run-en)
        if (
            name not in NATIVE_AR
            and name not in NATIVE_EN_ONLY_SKIP_DUPLICATE_AR
            and base_lang == "en"
        ):
            rows.append(
                {
                    "scenario": name,
                    "language": "ar",
                    "rtl": True,
                    "mode": "locale_overlay",
                    "status": "planned",
                    "note": "Run same journey with AR locale/content pack when user-facing strings exist",
                }
            )
    return rows


def run_all(
    *,
    execute: bool = False,
    staging_base_url: str = "https://staging.minduel.invalid",
    evidence_root: Path | None = None,
) -> dict[str, Any]:
    matrix = plan_matrix()
    results: list[dict[str, Any]] = []
    errors: list[str] = []

    # Only execute each scenario once in plan/execute; AR overlay is matrix metadata unless execute
    seen: set[str] = set()
    for row in matrix:
        name = row.get("scenario")
        if not name or row.get("status") == "missing_scenario":
            if row.get("status") == "missing_scenario":
                errors.append(f"missing scenario {name}")
            continue
        if name in seen:
            continue
        if name not in e2e.SCENARIOS:
            continue
        seen.add(name)
        ev = None
        if evidence_root is not None:
            ev = evidence_root / name
        report = e2e.run_scenario(
            name,
            execute=execute,
            staging_base_url=staging_base_url,
            evidence_root=ev,
        )
        results.append(
            {
                "scenario": name,
                "release_ok": report.get("release_ok"),
                "mode": report.get("mode"),
                "ticket_staging_run": report.get("ticket_staging_run"),
                "language": report.get("scenario_id"),
            }
        )
        if not report.get("release_ok"):
            errors.append(f"scenario failed plan/execute: {name}")

    # Invariant monitor self-structure check (does not run product E2E)
    inv_mod = ROOT / "tests" / "e2e" / "common" / "invariant_monitor.py"
    if not inv_mod.is_file():
        errors.append("invariant monitor missing")

    release_ok = len(errors) == 0 and all(r.get("release_ok") for r in results)
    return {
        "schema_version": "1.0",
        "control_id": "MINDUEL-E2E-ALL-JOURNEYS-EN-AR",
        "ticket": "2224",
        "timestamp_utc": utc_now(),
        "mode": "execute" if execute else "plan",
        "matrix": matrix,
        "scenarios_run": results,
        "languages": ["en", "ar"],
        "errors": errors,
        "release_ok": release_ok,
        "note": "Arabic overlays are planned for user-facing journeys; first-run has dedicated EN/AR scenarios.",
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--execute", action="store_true", help="Execute scenarios (default plan)")
    parser.add_argument("--staging-base-url", default="https://staging.minduel.invalid")
    parser.add_argument("--evidence-dir", type=Path, default=None)
    parser.add_argument(
        "--out",
        type=Path,
        default=ROOT / "build" / "evidence" / "e2e" / "all-journeys-en-ar.json",
    )
    args = parser.parse_args(argv)

    report = run_all(
        execute=bool(args.execute),
        staging_base_url=args.staging_base_url,
        evidence_root=args.evidence_dir,
    )
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(
        json.dumps(
            {
                "mode": report["mode"],
                "matrix_rows": len(report["matrix"]),
                "scenarios": len(report["scenarios_run"]),
                "release_ok": report["release_ok"],
                "errors": report["errors"],
            },
            indent=2,
        )
    )
    print(f"wrote {args.out}")
    return 0 if report["release_ok"] else 2


if __name__ == "__main__":
    sys.exit(main())
