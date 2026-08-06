#!/usr/bin/env python3
"""Verify approved English/Arabic content parity and review evidence by content class."""
from __future__ import annotations
import argparse, json
from pathlib import Path
import yaml

REQUIRED_CLASSES = {"assessment", "competition", "question", "policy", "notification", "moderation"}


def load(path: Path):
    if path.suffix == ".json":
        return json.loads(path.read_text(encoding="utf-8"))
    return yaml.safe_load(path.read_text(encoding="utf-8"))


def verify(root: Path, manifest_path: Path) -> list[str]:
    manifest = yaml.safe_load(manifest_path.read_text(encoding="utf-8"))
    errors, seen = [], set()
    for content_class in manifest.get("content_classes", []):
        name = content_class.get("name")
        seen.add(name)
        pairs = content_class.get("pairs", [])
        if not pairs:
            errors.append(f"approved bilingual content is absent: {name}")
        for pair in pairs:
            if pair.get("review_status") != "APPROVED" or not pair.get("reviewer"):
                errors.append(f"content pair is not approved: {name}/{pair.get('key')}")
            en, ar = root / str(pair.get("en")), root / str(pair.get("ar"))
            if not en.is_file() or not ar.is_file():
                errors.append(f"bilingual content file missing: {name}/{pair.get('key')}")
                continue
            left, right = load(en), load(ar)
            if isinstance(left, dict) and isinstance(right, dict) and set(left) != set(right):
                errors.append(f"bilingual key parity mismatch: {name}/{pair.get('key')}")
    errors.extend(f"content class missing: {name}" for name in sorted(REQUIRED_CLASSES - seen))
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--manifest", type=Path, default=Path("config/content/bilingual-content.yaml"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.manifest)
    except (OSError, ValueError, json.JSONDecodeError, yaml.YAMLError) as error:
        print(f"bilingual content verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
