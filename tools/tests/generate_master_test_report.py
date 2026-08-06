#!/usr/bin/env python3
"""Master test report generator (ticket 2176 / KB §31.7).

Produces a single structured report including build, config, dataset, environment,
timestamp, suite outcomes, coverage, defects and requirement mapping.

Does not execute product tests; aggregates supplied inputs and optional on-disk artefacts.
"""

from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUT = ROOT / "build" / "evidence" / "master-test-report.json"
DEFAULT_CATALOGUE = ROOT / "tests" / "test-catalogue.yaml"
DEFAULT_REQUIREMENTS = ROOT / "docs" / "traceability" / "requirements.yaml"
DEFAULT_RELEASE_GATES = ROOT / "docs" / "release" / "release-gates.yaml"
DEFAULT_DEFECTS = ROOT / "docs" / "release" / "defects.yaml"
DEFAULT_COVERAGE = ROOT / "config" / "coverage" / "jacoco-backend.yaml"
DEFAULT_FLAKE_EVAL = ROOT / "build" / "evidence" / "flake-evaluation.json"


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def load_yaml(path: Path) -> Any:
    if yaml is None:
        raise SystemExit("PyYAML is required: pip install pyyaml")
    if not path.is_file():
        return None
    return yaml.safe_load(path.read_text(encoding="utf-8"))


def load_json(path: Path) -> Any:
    if not path.is_file():
        return None
    return json.loads(path.read_text(encoding="utf-8"))


def requirement_mapping_from_catalogue(catalogue: dict[str, Any] | None) -> dict[str, list[str]]:
    mapping: dict[str, list[str]] = {}
    if not catalogue:
        return mapping
    for row in catalogue.get("tests") or []:
        if not isinstance(row, dict):
            continue
        tid = row.get("id")
        if not isinstance(tid, str):
            continue
        for req in row.get("requirements") or []:
            if isinstance(req, str) and req.strip():
                mapping.setdefault(req, []).append(tid)
    for req, ids in mapping.items():
        mapping[req] = sorted(set(ids))
    return mapping


def build_master_report(
    *,
    build: dict[str, Any],
    config: dict[str, Any],
    dataset: dict[str, Any],
    environment: dict[str, Any],
    outcomes: list[dict[str, Any]],
    coverage: dict[str, Any] | None,
    defects: dict[str, Any] | None,
    requirement_mapping: dict[str, list[str]],
    flake_evaluation: dict[str, Any] | None,
    release_gates: dict[str, Any] | None,
    timestamp_utc: str | None = None,
) -> dict[str, Any]:
    """Assemble master report document (KB §31.7)."""
    ts = timestamp_utc or utc_now()
    failed_suites = [o for o in outcomes if o.get("status") not in ("passed", "pass", "skipped_optional")]
    report = {
        "schema_version": "1.0",
        "control_id": "MINDUEL-MASTER-TEST-REPORT",
        "ticket": "2176",
        "knowledge_base": {
            "version": "2.0",
            "section": "31.7 Release test evidence — Master test report",
            "required_content": [
                "scope",
                "build",
                "environment",
                "requirement coverage",
                "defects",
                "exceptions",
                "approval",
            ],
        },
        "timestamp_utc": ts,
        "scope": {
            "description": "Minduel release-candidate test evidence aggregate",
            "suites": [o.get("suite_id") for o in outcomes if o.get("suite_id")],
            "required_for_commercial_release": True,
        },
        "build": build,
        "config": config,
        "dataset": dataset,
        "environment": environment,
        "outcomes": {
            "suites": outcomes,
            "summary": {
                "suite_count": len(outcomes),
                "failed_or_blocked": len(failed_suites),
                "all_required_passed": len(failed_suites) == 0 and len(outcomes) > 0,
            },
        },
        "coverage": coverage or {"status": "not_supplied"},
        "defects": defects or {"status": "not_supplied", "unresolved": {}},
        "requirement_mapping": {
            "count": len(requirement_mapping),
            "by_requirement": requirement_mapping,
        },
        "flake_evaluation": flake_evaluation
        or {
            "status": "not_supplied",
            "max_flake_rate": 0.005,
            "release_ok": None,
        },
        "release_gates": {
            "overall_status": (release_gates or {}).get("overall_status", "NOT_READY"),
            "source": "docs/release/release-gates.yaml",
            "note": "Master report does not flip gates to READY; objective evidence and approvers required.",
        },
        "exceptions": [],
        "approval": {
            "status": "PENDING",
            "approver_identities": [],
            "approved_at_utc": None,
        },
        "evidence_completeness": {
            "has_build": bool(build.get("id") or build.get("commit")),
            "has_config": bool(config),
            "has_dataset": bool(dataset.get("id") or dataset.get("path")),
            "has_environment": bool(environment.get("name")),
            "has_outcomes": len(outcomes) > 0,
            "has_requirement_mapping": len(requirement_mapping) > 0,
        },
    }
    complete = all(report["evidence_completeness"].values())
    report["evidence_completeness"]["complete"] = complete
    report["release_recommendation"] = (
        "HOLD"
        if not complete
        or report["release_gates"]["overall_status"] != "READY"
        or (flake_evaluation and flake_evaluation.get("release_ok") is False)
        or not report["outcomes"]["summary"]["all_required_passed"]
        else "CANDIDATE"
    )
    # Without full suite outcomes, always HOLD (default for generator without live runs).
    if len(outcomes) == 0:
        report["release_recommendation"] = "HOLD"
    return report


def default_inputs() -> dict[str, Any]:
    catalogue = load_yaml(DEFAULT_CATALOGUE)
    requirements = load_yaml(DEFAULT_REQUIREMENTS)
    release_gates = load_yaml(DEFAULT_RELEASE_GATES)
    defects = load_yaml(DEFAULT_DEFECTS)
    coverage_cfg = load_yaml(DEFAULT_COVERAGE)
    flake_eval = load_json(DEFAULT_FLAKE_EVAL)

    mapping = requirement_mapping_from_catalogue(catalogue if isinstance(catalogue, dict) else None)
    # Prefer catalogue mapping; annotate requirement register size when present.
    req_count = 0
    if isinstance(requirements, dict):
        req_count = len(requirements.get("requirements") or [])

    return {
        "build": {
            "id": "PENDING",
            "commit": "PENDING",
            "version": "0.1.0",
            "note": "Supply --build-json for a concrete release candidate.",
        },
        "config": {
            "versions_baseline": "minduel/config/versions.yaml",
            "jacoco": "minduel/config/coverage/jacoco-backend.yaml",
            "android_coverage": "minduel/config/coverage/android-coverage.yaml",
            "pit": "minduel/config/coverage/pit-mutation.yaml",
            "suite_manifests": [
                "minduel/tests/suites/static.yaml",
                "minduel/tests/suites/unit.yaml",
                "minduel/tests/suites/property.yaml",
                "minduel/tests/suites/mutation.yaml",
                "minduel/tests/suites/model-state-machine.yaml",
                "minduel/tests/suites/integration.yaml",
                "minduel/tests/suites/contract.yaml",
                "minduel/tests/suites/android-ui.yaml",
                "minduel/tests/suites/two-client-e2e.yaml",
                "minduel/tests/suites/security.yaml",
                "minduel/tests/suites/performance.yaml",
                "minduel/tests/suites/resilience.yaml",
                "minduel/tests/suites/operational.yaml",
            ],
        },
        "dataset": {
            "id": "synthetic-en-ar-v1",
            "path": "minduel/tests/datasets/synthetic",
            "languages": ["en", "ar"],
            "production_data_forbidden": True,
        },
        "environment": {
            "name": "ci-aggregate",
            "data_class": "synthetic_only",
            "region": "test",
        },
        "outcomes": [],
        "coverage": {
            "configuration": coverage_cfg,
            "measured": None,
            "note": "Measured JaCoCo/PIT/Android numbers attach after suite execution.",
        },
        "defects": defects if isinstance(defects, dict) else {"unresolved": {}},
        "requirement_mapping": mapping,
        "requirement_register_count": req_count,
        "flake_evaluation": flake_eval if isinstance(flake_eval, dict) else None,
        "release_gates": release_gates if isinstance(release_gates, dict) else None,
    }


def generate_from_defaults(
    *,
    build_overlay: dict[str, Any] | None = None,
    outcomes: list[dict[str, Any]] | None = None,
    timestamp_utc: str | None = None,
) -> dict[str, Any]:
    base = default_inputs()
    build = dict(base["build"])
    if build_overlay:
        build.update(build_overlay)
    return build_master_report(
        build=build,
        config=base["config"],
        dataset=base["dataset"],
        environment=base["environment"],
        outcomes=outcomes if outcomes is not None else base["outcomes"],
        coverage=base["coverage"],
        defects=base["defects"],
        requirement_mapping=base["requirement_mapping"],
        flake_evaluation=base["flake_evaluation"],
        release_gates=base["release_gates"],
        timestamp_utc=timestamp_utc,
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--build-json", type=Path, default=None, help="Optional build metadata JSON")
    parser.add_argument("--outcomes-json", type=Path, default=None, help="Optional suite outcomes JSON list")
    parser.add_argument("--timestamp-utc", default=None)
    args = parser.parse_args(argv)

    build_overlay = load_json(args.build_json) if args.build_json else None
    outcomes = load_json(args.outcomes_json) if args.outcomes_json else None
    if outcomes is not None and not isinstance(outcomes, list):
        raise SystemExit("--outcomes-json must be a JSON array")

    report = generate_from_defaults(
        build_overlay=build_overlay if isinstance(build_overlay, dict) else None,
        outcomes=outcomes if isinstance(outcomes, list) else None,
        timestamp_utc=args.timestamp_utc,
    )
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(f"wrote master test report -> {args.out}")
    print(f"release_recommendation={report['release_recommendation']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
