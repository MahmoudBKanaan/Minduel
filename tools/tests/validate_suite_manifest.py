#!/usr/bin/env python3
"""Validate Minduel test-suite manifests (tickets 2177+)."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

ROOT = Path(__file__).resolve().parents[2]
SUITES_DIR = ROOT / "tests" / "suites"
SCHEMA_PATH = SUITES_DIR / "schema.yaml"
REQUIRED_FIELDS = (
    "schema_version",
    "suite_id",
    "kind",
    "knowledge_base",
    "release_gate",
    "owners",
    "timeout",
    "environment",
    "commands",
    "artefacts",
)
GATE_STATUSES = {"NOT_READY", "READY", "BLOCKED", "WAIVED"}


def load_yaml(path: Path) -> Any:
    if yaml is None:
        raise SystemExit("PyYAML is required: pip install pyyaml")
    return yaml.safe_load(path.read_text(encoding="utf-8"))


def resolve_manifest_path(path: Path) -> Path:
    if path.is_file():
        return path
    candidate = SUITES_DIR / path.name
    if candidate.is_file():
        return candidate
    under_root = ROOT / path
    if under_root.is_file():
        return under_root
    return path


def validate_manifest(data: Any, *, path: Path | None = None) -> list[str]:
    label = path.name if path else "manifest"
    errors: list[str] = []
    if not isinstance(data, dict):
        return [f"{label}: root must be a mapping"]

    for field in REQUIRED_FIELDS:
        if field not in data:
            errors.append(f"{label}: missing required field {field}")

    suite_id = data.get("suite_id")
    if not isinstance(suite_id, str) or not suite_id.startswith("SUITE-"):
        errors.append(f"{label}: suite_id must start with SUITE-")

    kind = data.get("kind")
    if not isinstance(kind, str) or not kind:
        errors.append(f"{label}: kind must be a non-empty string")

    rg = data.get("release_gate") or {}
    if not isinstance(rg, dict):
        errors.append(f"{label}: release_gate must be a mapping")
    else:
        status = rg.get("status")
        if status not in GATE_STATUSES:
            errors.append(f"{label}: release_gate.status must be one of {sorted(GATE_STATUSES)}")
        if "gate_ids" not in rg or not isinstance(rg.get("gate_ids"), list):
            errors.append(f"{label}: release_gate.gate_ids must be a list")
        if "blocking" not in rg:
            errors.append(f"{label}: release_gate.blocking is required")

    owners = data.get("owners") or {}
    if not isinstance(owners, dict) or not owners.get("primary"):
        errors.append(f"{label}: owners.primary is required")

    timeout = data.get("timeout") or {}
    if not isinstance(timeout, dict) or not isinstance(timeout.get("total_seconds"), int):
        errors.append(f"{label}: timeout.total_seconds must be int")
    elif timeout["total_seconds"] <= 0:
        errors.append(f"{label}: timeout.total_seconds must be positive")

    env = data.get("environment") or {}
    if not isinstance(env, dict) or not env.get("name"):
        errors.append(f"{label}: environment.name is required")
    if isinstance(env, dict) and env.get("data_class") == "production":
        errors.append(f"{label}: environment.data_class must not be production")

    commands = data.get("commands")
    if not isinstance(commands, list) or not commands:
        errors.append(f"{label}: commands must be a non-empty list")
    else:
        ids: list[str] = []
        for i, cmd in enumerate(commands):
            cl = f"{label}.commands[{i}]"
            if not isinstance(cmd, dict):
                errors.append(f"{cl}: must be a mapping")
                continue
            cid = cmd.get("id")
            if not isinstance(cid, str) or not cid:
                errors.append(f"{cl}: id required")
            else:
                ids.append(cid)
            argv = cmd.get("argv")
            if not isinstance(argv, list) or not argv or not all(isinstance(a, str) for a in argv):
                errors.append(f"{cl}: argv must be a non-empty string list")
            if "working_directory" not in cmd:
                errors.append(f"{cl}: working_directory required")
            if "required" not in cmd:
                errors.append(f"{cl}: required flag required")
            if "description" not in cmd:
                errors.append(f"{cl}: description required")
        for cid in set(ids):
            if ids.count(cid) > 1:
                errors.append(f"{label}: duplicate command id {cid}")

    artefacts = data.get("artefacts")
    if not isinstance(artefacts, list) or not artefacts:
        errors.append(f"{label}: artefacts must be a non-empty list")

    return errors


def validate_path(path: Path) -> list[str]:
    resolved = resolve_manifest_path(path)
    if not resolved.is_file():
        return [f"missing suite manifest: {path}"]
    return validate_manifest(load_yaml(resolved), path=resolved)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifests", nargs="*", type=Path, help="Manifest paths")
    parser.add_argument(
        "--all",
        action="store_true",
        help="Validate all suites/*.yaml except schema/quarantine",
    )
    args = parser.parse_args(argv)

    paths: list[Path] = []
    if args.all:
        for p in sorted(SUITES_DIR.glob("*.yaml")):
            if p.name in {"schema.yaml", "quarantine.yaml"}:
                continue
            paths.append(p)
    paths.extend(args.manifests)

    if not paths:
        parser.error("provide manifests or --all")

    errors: list[str] = []
    if not SCHEMA_PATH.is_file():
        errors.append("missing schema.yaml")
    else:
        schema = load_yaml(SCHEMA_PATH)
        if not isinstance(schema, dict):
            errors.append("schema.yaml invalid")

    for path in paths:
        errors.extend(validate_path(path))

    seen: set[str] = set()
    unique: list[str] = []
    for e in errors:
        if e not in seen:
            seen.add(e)
            unique.append(e)

    if unique:
        print("FAIL: suite manifest validation")
        for e in unique:
            print(f"  - {e}")
        return 1
    print(f"OK: validated {len(paths)} suite manifest(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
