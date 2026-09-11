#!/usr/bin/env python3
"""Block public launch without moderation and operational readiness evidence."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
from pathlib import Path
from typing import Any
import yaml

REQUIRED_APPROVAL_ROLES = {"TrustSafety", "Operations", "Security"}


def validate(document: Any, *, commit: str, now: datetime | None = None) -> list[str]:
    errors: list[str] = []
    if not isinstance(document, dict):
        return ["operational readiness evidence must be a mapping"]
    if document.get("status") != "READY" or document.get("release_commit") != commit:
        errors.append("operational readiness is not READY for this release commit")

    staffing = document.get("moderation_staffing") or {}
    minimum = staffing.get("minimum_staffed_moderators")
    scheduled = staffing.get("scheduled_moderators")
    if (
        staffing.get("approved") is not True
        or not staffing.get("staffing_plan_evidence")
        or not isinstance(minimum, int)
        or minimum < 1
        or not isinstance(scheduled, int)
        or scheduled < minimum
    ):
        errors.append("moderation staffing evidence is missing or below the approved minimum")

    on_call = document.get("on_call") or {}
    if (
        on_call.get("approved") is not True
        or on_call.get("coverage") != "24x7"
        or not on_call.get("schedule_evidence")
    ):
        errors.append("24x7 on-call coverage evidence is missing")

    escalation = document.get("escalation") or {}
    functions = set(escalation.get("required_functions") or [])
    if escalation.get("approved") is not True or not escalation.get("contact_directory_evidence"):
        errors.append("escalation contact evidence is missing")
    if {"TrustSafety", "Engineering", "Operations", "Security", "PrivacyLegal"} - functions:
        errors.append("escalation contact functions are incomplete")

    training = document.get("training") or {}
    if (
        training.get("approved") is not True
        or not training.get("curriculum_evidence")
        or not training.get("completion_evidence")
    ):
        errors.append("required moderation training evidence is missing")
    try:
        expiry = datetime.fromisoformat(str(training.get("expires_at")).replace("Z", "+00:00"))
        if expiry.tzinfo is None or expiry <= (now or datetime.now(timezone.utc)):
            errors.append("moderation training evidence is expired")
    except (TypeError, ValueError):
        errors.append("moderation training expiry is missing or invalid")

    approved_roles = {
        row.get("role")
        for row in document.get("approvals") or []
        if isinstance(row, dict)
        and row.get("decision") == "APPROVE"
        and row.get("approver")
        and row.get("release_commit") == commit
    }
    missing = REQUIRED_APPROVAL_ROLES - approved_roles
    if missing:
        errors.append("operational readiness approvals missing: " + ", ".join(sorted(missing)))
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--evidence", type=Path, default=Path("docs/release/operational-readiness.yaml"))
    parser.add_argument("--commit", required=True)
    args = parser.parse_args()
    with args.evidence.open(encoding="utf-8") as stream:
        document = yaml.safe_load(stream)
    errors = validate(document, commit=args.commit)
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
