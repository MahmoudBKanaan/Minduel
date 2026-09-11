#!/usr/bin/env python3
"""Fail-closed validation for approved Minduel capacity evidence."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterable

import yaml


def _utc(value: Any, field: str, errors: list[str]) -> datetime | None:
    if not isinstance(value, str) or not value.strip():
        errors.append(f"{field} must be a UTC timestamp")
        return None
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        errors.append(f"{field} must be an ISO-8601 UTC timestamp")
        return None
    if parsed.tzinfo is None or parsed.utcoffset() != timezone.utc.utcoffset(parsed):
        errors.append(f"{field} must use UTC")
        return None
    return parsed


def validate_capacity_report(
    report: Any,
    policy: Any,
    *,
    now: datetime | None = None,
) -> list[str]:
    errors: list[str] = []
    if not isinstance(report, dict):
        return ["capacity report must be a mapping"]
    if not isinstance(policy, dict):
        return ["capacity policy must be a mapping"]

    if report.get("status") != "APPROVED":
        errors.append("capacity report status must be APPROVED")
    if report.get("outcome") != "PASS":
        errors.append("capacity report outcome must be PASS")
    digest = report.get("build_digest")
    if not isinstance(digest, str) or not digest.startswith("sha256:") or len(digest) != 71:
        errors.append("capacity report requires a sha256 build_digest")

    measured_at = _utc(report.get("measured_at"), "measured_at", errors)
    clock = now or datetime.now(timezone.utc)
    validity_days = policy.get("validity_days")
    if not isinstance(validity_days, int) or validity_days <= 0:
        errors.append("capacity policy validity_days must be a positive integer")
    elif measured_at is not None:
        age_seconds = (clock - measured_at).total_seconds()
        if age_seconds < 0:
            errors.append("capacity report measured_at is in the future")
        elif age_seconds > validity_days * 86400:
            errors.append(f"capacity report is older than the {validity_days}-day validity window")

    approved_roles = {
        row.get("role")
        for row in report.get("approvals", [])
        if isinstance(row, dict)
        and row.get("decision") == "APPROVE"
        and isinstance(row.get("approver"), str)
        and row.get("approver").strip()
    }
    required_roles = policy.get("required_approval_roles")
    if not isinstance(required_roles, list) or not required_roles:
        errors.append("capacity policy requires approval roles")
    else:
        missing_roles = set(required_roles) - approved_roles
        if missing_roles:
            errors.append("capacity report missing approvals: " + ", ".join(sorted(missing_roles)))

    intended = policy.get("intended_launch_envelope")
    tested = report.get("tested_capacity")
    if not isinstance(intended, dict) or not intended:
        errors.append("capacity policy requires an intended launch envelope")
    elif not isinstance(tested, dict):
        errors.append("capacity report tested_capacity must be a mapping")
    else:
        for dimension, required in intended.items():
            measured = tested.get(dimension)
            if not isinstance(required, (int, float)) or required <= 0:
                errors.append(f"invalid intended launch value: {dimension}")
            elif not isinstance(measured, (int, float)) or isinstance(measured, bool):
                errors.append(f"tested capacity missing or non-numeric: {dimension}")
            elif measured < required:
                errors.append(
                    f"tested capacity below intended launch envelope: "
                    f"{dimension}={measured} < {required}"
                )
    return errors


def load_yaml(path: Path) -> Any:
    with path.open(encoding="utf-8") as stream:
        return yaml.safe_load(stream)


def main(argv: Iterable[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", required=True, type=Path)
    parser.add_argument(
        "--policy",
        type=Path,
        default=Path("config/performance/capacity-gate.yaml"),
    )
    parser.add_argument("--evidence-root", required=True, type=Path)
    args = parser.parse_args(list(argv) if argv is not None else None)

    root = args.evidence_root.resolve()
    report_path = args.report.resolve()
    if report_path != root and root not in report_path.parents:
        print("ERROR: capacity report path escapes the evidence root")
        return 1
    if not report_path.is_file():
        print(f"ERROR: approved capacity report is absent: {args.report}")
        return 1
    try:
        errors = validate_capacity_report(load_yaml(report_path), load_yaml(args.policy))
    except (OSError, ValueError, yaml.YAMLError) as exc:
        print(f"ERROR: capacity report validation could not start: {exc}")
        return 2
    if errors:
        for error in errors:
            print(f"ERROR: {error}")
        return 1
    print(f"Approved capacity report is current and meets the intended launch envelope: {args.report}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
