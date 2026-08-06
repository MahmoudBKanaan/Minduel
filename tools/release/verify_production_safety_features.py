#!/usr/bin/env python3
"""Verify mandatory UGC/legal controls are enabled in the production build."""

from __future__ import annotations

import argparse
from pathlib import Path
import yaml

REQUIRED = {"report", "block", "terms_acceptance", "adult_eligibility"}
ENV_KEYS = {
    "report": "MINDUEL_FEATURE_REPORT_ENABLED",
    "block": "MINDUEL_FEATURE_BLOCK_ENABLED",
    "terms_acceptance": "MINDUEL_FEATURE_TERMS_ACCEPTANCE_ENABLED",
    "adult_eligibility": "MINDUEL_FEATURE_ADULT_ELIGIBILITY_ENABLED",
}


def parse_env(path: Path) -> dict[str, str]:
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if line and not line.lstrip().startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            result[key.strip()] = value.strip()
    return result


def validate(manifest: dict, environment: dict[str, str], root: Path) -> list[str]:
    errors: list[str] = []
    if manifest.get("build_flavor") != "production":
        errors.append("feature manifest must target production build flavor")
    features = manifest.get("features") or {}
    for feature in sorted(REQUIRED):
        row = features.get(feature) or {}
        if row.get("enabled") is not True:
            errors.append(f"required production feature disabled: {feature}")
        evidence = row.get("evidence")
        candidate = (root / str(evidence)).resolve()
        if not evidence or root.resolve() not in candidate.parents or not candidate.is_file():
            errors.append(f"missing or unsafe implementation evidence: {feature}")
        if environment.get(ENV_KEYS[feature], "").lower() != "true":
            errors.append(f"production environment does not enable: {feature}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, default=Path("config/release/production-features.yaml"))
    parser.add_argument("--environment", type=Path, default=Path("config/environments/production.env.template"))
    parser.add_argument("--root", type=Path, default=Path("."))
    args = parser.parse_args()
    with args.manifest.open(encoding="utf-8") as stream:
        manifest = yaml.safe_load(stream)
    errors = validate(manifest, parse_env(args.environment), args.root.resolve())
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
