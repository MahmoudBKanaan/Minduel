#!/usr/bin/env python3
"""Require operational enforcement and approved exception behaviour for retained data."""
from __future__ import annotations
import argparse
from pathlib import Path
import yaml

FIELDS = ("job", "test", "metric", "alert")


def verify(root: Path, manifest: Path) -> list[str]:
    document = yaml.safe_load(manifest.read_text(encoding="utf-8"))
    errors, seen = [], set()
    for category in document.get("categories", []):
        category_id = category.get("id")
        if not category_id or category_id in seen:
            errors.append(f"missing or duplicate retention category: {category_id}")
            continue
        seen.add(category_id)
        if category.get("enabled") is not True:
            errors.append(f"retention job disabled: {category_id}")
        for field in FIELDS:
            relative = category.get(field)
            if not relative:
                errors.append(f"retention {field} missing: {category_id}")
            elif field in {"job", "test", "alert"} and not (root / relative).is_file():
                errors.append(f"retention {field} path missing: {category_id}/{relative}")
        behaviour = category.get("exception_behaviour")
        if not isinstance(behaviour, dict) or not behaviour.get("policy") or not behaviour.get("approved_by"):
            errors.append(f"retention exception behaviour unapproved: {category_id}")
    if not seen:
        errors.append("no retained data categories declared")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--manifest", type=Path, default=Path("config/retention/jobs.yaml"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.manifest)
    except (OSError, yaml.YAMLError) as error:
        print(f"retention verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
