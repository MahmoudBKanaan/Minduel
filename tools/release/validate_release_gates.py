#!/usr/bin/env python3
"""Validate Minduel commercial release-gate evidence and approvals."""

from __future__ import annotations

import argparse
from pathlib import Path
import sys
from typing import Any, Iterable

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

REQUIRED_GATES = (
    "Specification",
    "Implementation",
    "Assessment",
    "Safety",
    "LegalPrivacy",
    "Security",
    "Reliability",
    "Performance",
    "DDoSAbuse",
    "AccessibilityLocalisation",
    "Operations",
    "StoreRelease",
)
VALID_OVERALL_STATUSES = {"NOT_READY", "READY"}


def _nonempty_strings(value: Any) -> bool:
    return (
        isinstance(value, list)
        and bool(value)
        and all(isinstance(item, str) and item.strip() for item in value)
    )


def validate_release_gates(document: Any, require_ready: bool = False) -> list[str]:
    errors: list[str] = []
    if not isinstance(document, dict):
        return ["release-gate root must be a mapping"]

    overall = document.get("overall_status")
    if overall not in VALID_OVERALL_STATUSES:
        errors.append(f"invalid overall_status: {overall!r}")
    if require_ready and overall != "READY":
        errors.append("release verification requires overall_status READY")

    gates = document.get("gates")
    if not isinstance(gates, list):
        return errors + ["gates must be a list"]

    identifiers = [gate.get("id") for gate in gates if isinstance(gate, dict)]
    for required in REQUIRED_GATES:
        count = identifiers.count(required)
        if count == 0:
            errors.append(f"missing gate: {required}")
        elif count > 1:
            errors.append(f"duplicate gate: {required}")
    for identifier in sorted({item for item in identifiers if isinstance(item, str)}):
        if identifier not in REQUIRED_GATES:
            errors.append(f"unknown gate: {identifier}")

    for index, gate in enumerate(gates, start=1):
        if not isinstance(gate, dict):
            errors.append(f"gate row {index} must be a mapping")
            continue
        identifier = gate.get("id", f"row {index}")
        applicable = gate.get("applicable")
        if not isinstance(applicable, bool):
            errors.append(f"{identifier}: applicable must be boolean")
            continue
        if overall == "READY" and applicable:
            if not _nonempty_strings(gate.get("evidence_paths")):
                errors.append(f"{identifier}: READY gate requires evidence paths")
            if not _nonempty_strings(gate.get("approver_identities")):
                errors.append(f"{identifier}: READY gate requires approver identities")

    return errors


def default_manifest() -> Path:
    return Path(__file__).resolve().parents[2] / "docs" / "release" / "release-gates.yaml"


def load_manifest(path: Path) -> Any:
    if yaml is None:
        raise RuntimeError("PyYAML is required to read release-gates.yaml")
    with path.open("r", encoding="utf-8") as stream:
        return yaml.safe_load(stream)


def main(argv: Iterable[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", nargs="?", type=Path, default=default_manifest())
    parser.add_argument("--require-ready", action="store_true")
    args = parser.parse_args(list(argv) if argv is not None else None)
    try:
        document = load_manifest(args.manifest)
    except (OSError, RuntimeError, ValueError) as exc:
        print(f"release-gate validation could not start: {exc}", file=sys.stderr)
        return 2

    errors = validate_release_gates(document, require_ready=args.require_ready)
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1
    print(f"Release gates valid for status {document['overall_status']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
