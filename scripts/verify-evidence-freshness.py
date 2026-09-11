#!/usr/bin/env python3
"""Validate mandatory release evidence files and their configured validity windows."""
from __future__ import annotations
import argparse
from datetime import datetime, timedelta, timezone
from pathlib import Path
import yaml

REQUIRED = {"tests", "pentest", "load", "restore", "legal", "privacy", "accessibility", "bilingual", "staffing"}


def timestamp(value) -> datetime:
    parsed = datetime.fromisoformat(str(value).replace("Z", "+00:00"))
    if parsed.tzinfo is None:
        raise ValueError("timestamp must include timezone")
    return parsed.astimezone(timezone.utc)


def verify(root: Path, policy: Path, now: datetime | None = None) -> list[str]:
    now = now or datetime.now(timezone.utc)
    document = yaml.safe_load(policy.read_text(encoding="utf-8"))
    errors, seen = [], set()
    for item in document.get("evidence", []):
        evidence_id = item.get("id")
        if not evidence_id or evidence_id in seen:
            errors.append(f"missing or duplicate evidence type: {evidence_id}")
            continue
        seen.add(evidence_id)
        relative = item.get("path")
        if not relative or not (root / relative).is_file():
            errors.append(f"evidence file missing: {evidence_id}")
        try:
            generated = timestamp(item.get("generated_at"))
            expires = timestamp(item.get("expires_at"))
            maximum = int(item.get("maximum_age_days"))
            if maximum <= 0:
                raise ValueError("maximum age must be positive")
            if generated > now + timedelta(minutes=5):
                errors.append(f"evidence generated in future: {evidence_id}")
            if expires <= now:
                errors.append(f"evidence expired: {evidence_id}")
            if expires > generated + timedelta(days=maximum):
                errors.append(f"evidence expiry exceeds policy: {evidence_id}")
            if now - generated > timedelta(days=maximum):
                errors.append(f"evidence older than maximum age: {evidence_id}")
        except (TypeError, ValueError):
            errors.append(f"invalid evidence validity metadata: {evidence_id}")
    errors.extend(f"evidence type missing: {name}" for name in sorted(REQUIRED - seen))
    errors.extend(f"unexpected evidence type: {name}" for name in sorted(seen - REQUIRED))
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--policy", type=Path, default=Path("config/release/evidence-freshness.yaml"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.policy)
    except (OSError, yaml.YAMLError) as error:
        print(f"evidence freshness verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
