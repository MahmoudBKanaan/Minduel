#!/usr/bin/env python3
"""Verify that S-01 through S-27 map to every required Android delivery surface."""
from __future__ import annotations
import argparse
from pathlib import Path
import yaml

REQUIRED_FIELDS = {"route", "view_model", "compose_screen", "strings", "accessibility_test", "e2e_test"}
EXPECTED_IDS = {f"S-{number:02d}" for number in range(1, 28)}


def verify(root: Path, catalogue_path: Path) -> list[str]:
    document = yaml.safe_load(catalogue_path.read_text(encoding="utf-8"))
    screens = document.get("screens", []) if isinstance(document, dict) else []
    errors, seen = [], set()
    for screen in screens:
        screen_id = screen.get("id")
        if screen_id in seen:
            errors.append(f"duplicate screen: {screen_id}")
        seen.add(screen_id)
        missing = REQUIRED_FIELDS - screen.keys()
        if missing:
            errors.append(f"{screen_id} lacks mappings: {', '.join(sorted(missing))}")
        for field in REQUIRED_FIELDS:
            relative = screen.get(field)
            if relative and not (root / relative).is_file():
                errors.append(f"{screen_id} {field} path missing: {relative}")
    for missing_id in sorted(EXPECTED_IDS - seen):
        errors.append(f"screen catalogue entry missing: {missing_id}")
    for extra_id in sorted(seen - EXPECTED_IDS):
        errors.append(f"unexpected screen catalogue entry: {extra_id}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--catalogue", type=Path, default=Path("config/android/screen-catalogue.yaml"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.catalogue)
    except (OSError, yaml.YAMLError) as error:
        print(f"screen catalogue verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
