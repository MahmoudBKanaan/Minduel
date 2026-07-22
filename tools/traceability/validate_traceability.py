#!/usr/bin/env python3
"""Validate Minduel's machine-readable requirement traceability register."""

from __future__ import annotations

import argparse
from collections import Counter
from pathlib import Path
import sys
from typing import Any, Iterable

try:
    import yaml
except ImportError:  # pragma: no cover - environment/configuration failure
    yaml = None

VALID_RANGES = {
    "D": range(1, 41),
    "FR": range(1, 61),
    "BR": range(1, 61),
    "NFR": range(1, 41),
    "PRIV": range(1, 11),
    "VAL": range(1, 11),
}
VALID_IDS = {
    f"{prefix}-{number:03d}"
    for prefix, numbers in VALID_RANGES.items()
    for number in numbers
}
VALID_STATUSES = {
    "documented",
    "planned",
    "in-progress",
    "implemented",
    "verified",
    "blocked",
    "deferred",
    "not-applicable",
    "released",
}


def _has_values(value: Any) -> bool:
    if isinstance(value, str):
        return bool(value.strip())
    if isinstance(value, (list, tuple, set)):
        return bool(value) and all(isinstance(item, str) and item.strip() for item in value)
    return False


def validate_register(document: Any) -> list[str]:
    """Return deterministic validation errors; an empty list means valid."""
    errors: list[str] = []
    if not isinstance(document, dict):
        return ["register root must be a mapping"]

    rows = document.get("requirements")
    if not isinstance(rows, list):
        return ["requirements must be a list"]

    identifiers = [
        row.get("id")
        for row in rows
        if isinstance(row, dict) and isinstance(row.get("id"), str)
    ]
    for identifier, count in sorted(Counter(identifiers).items()):
        if count > 1:
            errors.append(f"duplicate ID: {identifier}")

    for index, row in enumerate(rows, start=1):
        label = f"row {index}"
        if not isinstance(row, dict):
            errors.append(f"{label}: record must be a mapping")
            continue

        identifier = row.get("id")
        if not isinstance(identifier, str) or not identifier.strip():
            errors.append(f"{label}: missing ID")
            label = f"row {index}"
        else:
            label = identifier
            if identifier not in VALID_IDS:
                errors.append(f"{label}: unknown ID")

        if not _has_values(row.get("implementation_path")):
            errors.append(f"{label}: missing implementation path")
        if not _has_values(row.get("test_ids")):
            errors.append(f"{label}: missing tests")

        status = row.get("release_status")
        if status not in VALID_STATUSES:
            errors.append(f"{label}: invalid status: {status!r}")

        release_scope = row.get("release_scope", False)
        if not isinstance(release_scope, bool):
            errors.append(f"{label}: release_scope must be boolean")
        elif release_scope and not _has_values(row.get("evidence")):
            errors.append(f"{label}: release-scope row has no evidence")

    return errors


def load_register(path: Path) -> Any:
    if yaml is None:
        raise RuntimeError("PyYAML is required to read requirements.yaml")
    with path.open("r", encoding="utf-8") as stream:
        return yaml.safe_load(stream)


def default_register() -> Path:
    return Path(__file__).resolve().parents[2] / "docs" / "traceability" / "requirements.yaml"


def main(argv: Iterable[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("register", nargs="?", type=Path, default=default_register())
    args = parser.parse_args(list(argv) if argv is not None else None)
    try:
        document = load_register(args.register)
    except (OSError, RuntimeError, ValueError) as exc:
        print(f"traceability validation could not start: {exc}", file=sys.stderr)
        return 2

    errors = validate_register(document)
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1

    print(f"Traceability valid: {len(document['requirements'])} records")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

