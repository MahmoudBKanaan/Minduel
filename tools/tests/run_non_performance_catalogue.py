#!/usr/bin/env python3
"""Non-performance test catalogue runner and defect gate (ticket 2190 / KB §31.2–31.3).

Plans or executes every required suite except performance. Fails the release
evaluation when any critical defect remains open, or any high defect remains
without a complete multi-owner risk acceptance.

Default mode is --plan (no suite command execution). Use --execute only in CI
when intentionally running the full non-performance catalogue.
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

ROOT = Path(__file__).resolve().parents[2]
SUITES_DIR = ROOT / "tests" / "suites"
DEFECTS_PATH = ROOT / "docs" / "release" / "defects.yaml"
RISK_PATH = ROOT / "docs" / "release" / "risk-acceptances.yaml"
DEFAULT_OUT = ROOT / "build" / "evidence" / "non-performance-catalogue-result.json"

# KB §31.3 layers excluding Performance (ticket 2190).
NON_PERFORMANCE_SUITE_STEMS = (
    "static",
    "unit",
    "property",
    "mutation",
    "model-state-machine",
    "integration",
    "contract",
    "android-ui",
    "two-client-e2e",
    "security",
    "resilience",
    "operational",
)

REQUIRED_RISK_ROLES = (
    "Product",
    "Engineering",
    "Security",
    "Privacy",
    "Operations",
    "Safety",
)


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def load_yaml(path: Path) -> Any:
    if yaml is None:
        raise SystemExit("PyYAML is required: pip install pyyaml")
    if not path.is_file():
        return None
    return yaml.safe_load(path.read_text(encoding="utf-8"))


def list_non_performance_manifests(suites_dir: Path = SUITES_DIR) -> list[Path]:
    paths: list[Path] = []
    for stem in NON_PERFORMANCE_SUITE_STEMS:
        path = suites_dir / f"{stem}.yaml"
        if path.is_file():
            paths.append(path)
    return paths


def _as_int_count(value: Any) -> int | None:
    if value is None:
        return None
    if isinstance(value, bool):
        return None
    if isinstance(value, int):
        return value
    if isinstance(value, str) and value.isdigit():
        return int(value)
    return None


def evaluate_defects_and_risk(
    defects: dict[str, Any] | None,
    risk_doc: dict[str, Any] | None,
    *,
    required_roles: tuple[str, ...] = REQUIRED_RISK_ROLES,
) -> dict[str, Any]:
    """Return gate evaluation. release_ok False if critical open or high unaccepted."""
    errors: list[str] = []
    if not isinstance(defects, dict):
        return {
            "release_ok": False,
            "errors": ["defects register missing or invalid"],
            "critical_open": None,
            "high_open_unaccepted": None,
        }

    unresolved = defects.get("unresolved") or {}
    critical = _as_int_count(unresolved.get("critical"))
    high = _as_int_count(unresolved.get("high"))

    if critical is None:
        errors.append("defects.unresolved.critical must be an integer (null is not allowed for catalogue run)")
    elif critical > 0:
        errors.append(
            f"{critical} unresolved critical defect(s); critical cannot be risk-accepted for release (KB §31.2)"
        )

    if high is None:
        errors.append("defects.unresolved.high must be an integer (null is not allowed for catalogue run)")

    acceptances = []
    if isinstance(risk_doc, dict):
        acceptances = [a for a in (risk_doc.get("acceptances") or []) if isinstance(a, dict)]

    complete_high_acceptances = 0
    for acc in acceptances:
        if str(acc.get("severity", "")).lower() != "high":
            if str(acc.get("severity", "")).lower() == "critical":
                errors.append(
                    f"risk acceptance {acc.get('id')}: critical defects cannot be accepted for commercial release"
                )
            continue
        approvers = acc.get("approvers") or []
        roles_present = {
            str(a.get("role"))
            for a in approvers
            if isinstance(a, dict) and a.get("identity") and a.get("approved_at_utc")
        }
        missing = [r for r in required_roles if r not in roles_present]
        if missing:
            errors.append(
                f"risk acceptance {acc.get('id')}: incomplete multi-owner approval; missing {missing}"
            )
        else:
            complete_high_acceptances += 1

    # Item-level high open without acceptance
    open_high_items = []
    for item in defects.get("items") or []:
        if not isinstance(item, dict):
            continue
        if str(item.get("status", "open")).lower() not in ("open", "unresolved", "active"):
            continue
        sev = str(item.get("severity", "")).lower()
        if sev == "critical":
            # already counted via critical field; also flag explicitly
            if critical == 0:
                errors.append(f"open critical item {item.get('id')} but unresolved.critical is 0")
        if sev == "high":
            ra = item.get("risk_acceptance_id")
            if not ra:
                open_high_items.append(item.get("id") or "unknown")
            else:
                matched = next((a for a in acceptances if a.get("id") == ra), None)
                if not matched:
                    open_high_items.append(item.get("id") or "unknown")

    if high is not None and high > 0:
        if complete_high_acceptances < high and not open_high_items:
            # Count-based register without items: require at least `high` complete acceptances
            errors.append(
                f"{high} unresolved high defect(s) without sufficient formal multi-owner risk acceptance "
                f"(complete_acceptances={complete_high_acceptances})"
            )
        for hid in open_high_items:
            errors.append(f"high defect {hid} open without complete multi-owner risk acceptance")

    if high is not None and high == 0 and open_high_items:
        for hid in open_high_items:
            errors.append(f"high defect {hid} open without complete multi-owner risk acceptance")

    return {
        "release_ok": len(errors) == 0,
        "errors": errors,
        "critical_open": critical,
        "high_open": high,
        "high_open_unaccepted": open_high_items,
        "complete_high_acceptances": complete_high_acceptances,
        "knowledge_base": {
            "rule": "0 critical; 0 high unless formally accepted by all release approvers",
            "section": "31.2",
        },
        "evaluated_at_utc": utc_now(),
    }


@dataclass
class SuitePlanEntry:
    stem: str
    path: str
    suite_id: str
    kind: str
    required_for_release: bool
    command_count: int
    required_commands: list[str] = field(default_factory=list)


def plan_suites(manifests: list[Path]) -> list[SuitePlanEntry]:
    plan: list[SuitePlanEntry] = []
    for path in manifests:
        data = load_yaml(path) or {}
        commands = data.get("commands") or []
        required = [
            str(c.get("id"))
            for c in commands
            if isinstance(c, dict) and c.get("required") is True
        ]
        plan.append(
            SuitePlanEntry(
                stem=path.stem,
                path=str(path.relative_to(ROOT)).replace("\\", "/")
                if path.is_relative_to(ROOT)
                else str(path),
                suite_id=str(data.get("suite_id") or path.stem),
                kind=str(data.get("kind") or ""),
                required_for_release=bool(data.get("required_for_release", True)),
                command_count=len(commands) if isinstance(commands, list) else 0,
                required_commands=required,
            )
        )
    return plan


def execute_suite_commands(
    manifest_path: Path,
    *,
    dry_run: bool = True,
    only_required: bool = True,
) -> dict[str, Any]:
    """Optionally run suite commands. dry_run records plan without subprocess."""
    data = load_yaml(manifest_path) or {}
    results: list[dict[str, Any]] = []
    commands = data.get("commands") or []
    for cmd in commands:
        if not isinstance(cmd, dict):
            continue
        if only_required and cmd.get("required") is not True:
            continue
        argv = cmd.get("argv") or []
        cwd = ROOT / str(cmd.get("working_directory") or ".")
        entry: dict[str, Any] = {
            "id": cmd.get("id"),
            "argv": argv,
            "working_directory": str(cwd),
            "status": "planned" if dry_run else "running",
        }
        if dry_run:
            entry["status"] = "planned"
            results.append(entry)
            continue
        try:
            completed = subprocess.run(
                list(argv),
                cwd=str(cwd),
                check=False,
                capture_output=True,
                text=True,
            )
            entry["status"] = "passed" if completed.returncode == 0 else "failed"
            entry["returncode"] = completed.returncode
            entry["stdout_tail"] = (completed.stdout or "")[-2000:]
            entry["stderr_tail"] = (completed.stderr or "")[-2000:]
        except OSError as exc:
            entry["status"] = "error"
            entry["error"] = str(exc)
        results.append(entry)
    failed = [r for r in results if r.get("status") in ("failed", "error")]
    return {
        "suite_id": data.get("suite_id"),
        "manifest": str(manifest_path),
        "commands": results,
        "passed": len(failed) == 0,
    }


def run_catalogue(
    *,
    execute: bool = False,
    defects_path: Path = DEFECTS_PATH,
    risk_path: Path = RISK_PATH,
    suites_dir: Path = SUITES_DIR,
) -> dict[str, Any]:
    manifests = list_non_performance_manifests(suites_dir)
    missing = [
        stem
        for stem in NON_PERFORMANCE_SUITE_STEMS
        if not (suites_dir / f"{stem}.yaml").is_file()
    ]
    plan = plan_suites(manifests)
    defects = load_yaml(defects_path)
    risk = load_yaml(risk_path)
    defect_gate = evaluate_defects_and_risk(
        defects if isinstance(defects, dict) else None,
        risk if isinstance(risk, dict) else None,
    )

    suite_results: list[dict[str, Any]] = []
    if execute:
        for path in manifests:
            suite_results.append(execute_suite_commands(path, dry_run=False))
    else:
        for path in manifests:
            suite_results.append(execute_suite_commands(path, dry_run=True))

    suite_failures = [s for s in suite_results if execute and not s.get("passed")]
    errors = list(defect_gate.get("errors") or [])
    if missing:
        errors.append(f"missing non-performance suite manifests: {missing}")
    if suite_failures:
        errors.append(f"{len(suite_failures)} suite(s) failed execution")
    if not execute:
        # Plan mode still fails release if defects/missing suites block.
        pass

    # Catalogue is not complete for release until defect gate passes AND (if execute) all suites pass.
    # In plan mode, suite execution is not claimed.
    release_ok = defect_gate.get("release_ok") is True and not missing and (not execute or not suite_failures)

    return {
        "schema_version": "1.0",
        "control_id": "MINDUEL-NON-PERFORMANCE-CATALOGUE",
        "ticket": "2190",
        "timestamp_utc": utc_now(),
        "mode": "execute" if execute else "plan",
        "excluded_suites": ["performance"],
        "non_performance_stems": list(NON_PERFORMANCE_SUITE_STEMS),
        "manifests_found": [p.name for p in manifests],
        "missing_manifests": missing,
        "plan": [
            {
                "stem": e.stem,
                "path": e.path,
                "suite_id": e.suite_id,
                "kind": e.kind,
                "required_for_release": e.required_for_release,
                "command_count": e.command_count,
                "required_commands": e.required_commands,
            }
            for e in plan
        ],
        "defect_gate": defect_gate,
        "suite_results": suite_results,
        "release_ok": release_ok,
        "errors": errors,
        "knowledge_base": {
            "section": "31.2 / 31.3",
            "unresolved_defects": "0 critical; 0 high unless formally accepted by all release approvers",
            "note": "Performance suite is excluded from this catalogue run (ticket 2190).",
        },
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--execute",
        action="store_true",
        help="Execute suite commands (default is plan-only; does not run product tests unless set)",
    )
    parser.add_argument("--plan", action="store_true", help="Explicit plan-only mode (default)")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--defects", type=Path, default=DEFECTS_PATH)
    parser.add_argument("--risk-acceptances", type=Path, default=RISK_PATH)
    args = parser.parse_args(argv)

    execute = bool(args.execute) and not args.plan
    result = run_catalogue(
        execute=execute,
        defects_path=args.defects,
        risk_path=args.risk_acceptances,
    )
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps({"release_ok": result["release_ok"], "mode": result["mode"], "errors": result["errors"]}, indent=2))
    print(f"wrote {args.out}")
    return 0 if result["release_ok"] else 2


if __name__ == "__main__":
    sys.exit(main())
