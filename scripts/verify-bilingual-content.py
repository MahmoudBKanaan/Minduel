#!/usr/bin/env python3
"""Verify approved English/Arabic content parity and review evidence by content class."""
from __future__ import annotations
import argparse, json, unicodedata
from pathlib import Path
import yaml

REQUIRED_CLASSES = {"assessment", "competition", "question", "policy", "notification", "moderation"}


def load(path: Path):
    if path.suffix == ".json":
        return json.loads(path.read_text(encoding="utf-8"))
    return yaml.safe_load(path.read_text(encoding="utf-8"))


def validate_unicode(value, location: str, errors: list[str]) -> None:
    if isinstance(value, str):
        if unicodedata.normalize("NFC", value) != value:
            errors.append(f"content is not Unicode NFC: {location}")
        if "\x00" in value or any(ord(char) < 32 and char not in "\n\t" for char in value):
            errors.append(f"content contains forbidden control characters: {location}")
    elif isinstance(value, dict):
        for key, child in value.items():
            validate_unicode(key, f"{location}.{key}", errors)
            validate_unicode(child, f"{location}.{key}", errors)
    elif isinstance(value, list):
        for index, child in enumerate(value):
            validate_unicode(child, f"{location}[{index}]", errors)


def validate_question_capacity(left, right, name: str, errors: list[str]) -> None:
    for language, content in (("en", left), ("ar", right)):
        rows = content.get("questions", []) if isinstance(content, dict) else []
        eligible = [row for row in rows if isinstance(row, dict) and row.get("eligible") is True]
        keys = [row.get("stableKey") for row in eligible]
        if len(keys) < 10 or len(set(keys)) < 10:
            errors.append(f"content pack cannot support ten eligible non-repeating questions: {name}/{language}")
        for row in eligible:
            if not row.get("sourceRef") or not row.get("licenceRef"):
                errors.append(f"question source/licence metadata missing: {name}/{language}/{row.get('stableKey')}")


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
            try:
                en.resolve().relative_to(root)
                ar.resolve().relative_to(root)
            except ValueError:
                errors.append(f"bilingual content path escapes root: {name}/{pair.get('key')}")
                continue
            if not en.is_file() or not ar.is_file():
                errors.append(f"bilingual content file missing: {name}/{pair.get('key')}")
                continue
            left, right = load(en), load(ar)
            validate_unicode(left, f"{name}/{pair.get('key')}/en", errors)
            validate_unicode(right, f"{name}/{pair.get('key')}/ar", errors)
            if isinstance(left, dict) and isinstance(right, dict) and set(left) != set(right):
                errors.append(f"bilingual key parity mismatch: {name}/{pair.get('key')}")
            if name == "question":
                validate_question_capacity(left, right, str(pair.get("key")), errors)
    errors.extend(f"content class missing: {name}" for name in sorted(REQUIRED_CLASSES - seen))
    if manifest.get("status") != "READY":
        errors.append("bilingual content manifest status must be READY")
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
