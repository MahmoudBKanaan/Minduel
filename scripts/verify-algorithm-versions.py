#!/usr/bin/env python3
"""Prove every governed algorithm version is retained immutably with historical battles."""
from __future__ import annotations
import argparse
from pathlib import Path

REQUIRED_COLUMNS = {
    "assessment": "assessment_version_a",
    "vector": "vector_version_a",
    "matching": "matching_algorithm_version",
    "recommendation": "recommendation_algorithm_version",
    "question-selection": "question_selection_version",
    "scoring": "scoring_rule_version",
    "progression": "progression_rule_version",
}


def verify(root: Path) -> list[str]:
    migrations = "\n".join(
        path.read_text(encoding="utf-8", errors="replace").lower()
        for path in root.glob("backend/*/src/main/resources/db/migration/*.sql")
    )
    battle_sources = "\n".join(
        path.read_text(encoding="utf-8", errors="replace").lower()
        for path in root.glob("backend/battle/src/main/java/**/*.java")
    )
    errors = []
    for algorithm, column in REQUIRED_COLUMNS.items():
        if column not in migrations:
            errors.append(f"historical battle column missing for {algorithm}: {column}")
        if column not in battle_sources and "".join(part.title() for part in column.split("_")).lower() not in battle_sources.replace("_", ""):
            errors.append(f"battle persistence mapping missing for {algorithm}: {column}")
    for column in REQUIRED_COLUMNS.values():
        if f"new.{column} is distinct from old.{column}" not in migrations:
            errors.append(f"historical version is mutable: {column}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    args = parser.parse_args()
    errors = verify(args.root.resolve())
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
