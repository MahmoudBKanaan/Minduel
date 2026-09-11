#!/usr/bin/env python3
"""Validate KB §31.2 coverage and mutation configuration (tickets 2172–2174).

Does not run JaCoCo, PIT or Gradle — structural checks only.
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

try:
    import yaml
except ImportError as exc:  # pragma: no cover
    raise SystemExit("PyYAML is required: pip install pyyaml") from exc

MINDUEL_ROOT = Path(__file__).resolve().parents[2]
CONFIG_DIR = MINDUEL_ROOT / "config" / "coverage"
BACKEND_POM = MINDUEL_ROOT / "backend" / "pom.xml"
ANDROID_COVERAGE_SCRIPT = MINDUEL_ROOT / "android" / "gradle" / "minduel-coverage.gradle.kts"
ANDROID_BUILD = MINDUEL_ROOT / "android" / "build.gradle.kts"

JACOCO_FILE = CONFIG_DIR / "jacoco-backend.yaml"
ANDROID_FILE = CONFIG_DIR / "android-coverage.yaml"
PIT_FILE = CONFIG_DIR / "pit-mutation.yaml"


def _load(path: Path) -> dict:
    with path.open(encoding="utf-8") as fh:
        data = yaml.safe_load(fh)
    if not isinstance(data, dict):
        raise ValueError(f"{path} must be a mapping")
    return data


def validate_jacoco(data: dict) -> list[str]:
    errors: list[str] = []
    overall = data.get("overall") or {}
    if float(overall.get("line_covered_ratio_minimum", 0)) != 0.85:
        errors.append("jacoco overall line must be 0.85")
    if float(overall.get("branch_covered_ratio_minimum", 0)) != 0.80:
        errors.append("jacoco overall branch must be 0.80")
    elevated = {e["id"]: e for e in data.get("elevated_branch") or [] if isinstance(e, dict)}
    critical = elevated.get("battle_scoring_result_progression")
    if not critical or float(critical.get("branch_covered_ratio_minimum", 0)) != 0.95:
        errors.append("jacoco battle/scoring/result/progression branch must be 0.95")
    security = elevated.get("auth_authorisation_deletion_reservation")
    if not security or float(security.get("branch_covered_ratio_minimum", 0)) != 0.90:
        errors.append("jacoco auth/deletion/reservation branch must be 0.90")
    return errors


def validate_android(data: dict) -> list[str]:
    errors: list[str] = []
    block = data.get("viewmodel_use_case_repository") or {}
    if float(block.get("line_covered_ratio_minimum", 0)) != 0.85:
        errors.append("android line must be 0.85")
    if float(block.get("branch_covered_ratio_minimum", 0)) != 0.80:
        errors.append("android branch must be 0.80")
    if not ANDROID_COVERAGE_SCRIPT.is_file():
        errors.append(f"missing {ANDROID_COVERAGE_SCRIPT}")
    else:
        text = ANDROID_COVERAGE_SCRIPT.read_text(encoding="utf-8")
        if "0.85" not in text or "0.80" not in text:
            errors.append("android coverage script must encode 0.85 line and 0.80 branch")
    if not ANDROID_BUILD.is_file() or "minduel-coverage.gradle.kts" not in ANDROID_BUILD.read_text(
        encoding="utf-8"
    ):
        errors.append("android root build must apply minduel-coverage.gradle.kts")
    return errors


def validate_pit(data: dict) -> list[str]:
    errors: list[str] = []
    if int(data.get("mutation_threshold_percent", 0)) < 75:
        errors.append("pit mutation_threshold_percent must be >= 75")
    targets = data.get("targets") or []
    required_ids = {"vector", "matching", "reservation", "battle_result", "progression", "authorisation"}
    present = {t.get("id") for t in targets if isinstance(t, dict)}
    missing = required_ids - present
    if missing:
        errors.append(f"pit targets missing: {sorted(missing)}")
    return errors


def validate_parent_pom() -> list[str]:
    errors: list[str] = []
    if not BACKEND_POM.is_file():
        return [f"missing {BACKEND_POM}"]
    text = BACKEND_POM.read_text(encoding="utf-8")
    for needle in (
        "jacoco.line.minimum",
        "jacoco.branch.minimum",
        "jacoco.branch.critical.minimum",
        "jacoco.branch.security.minimum",
        "pitest.mutationThreshold",
        "0.85",
        "0.80",
        "0.95",
        "0.90",
        "75",
    ):
        if needle not in text:
            errors.append(f"backend parent pom missing {needle}")
    module_checks = {
        "battle": ("jacoco-check-scoring", "pitest-maven", "mutationThreshold"),
        "assessment": ("jacoco-check-overall", "pitest-maven", "AffinityVectorCalculator"),
        "matchmaking": ("jacoco-check-reservation", "PairScoreCalculator", "mutationThreshold"),
        "progression": ("jacoco-check-progression", "ExperienceCalculator", "mutationThreshold"),
        "identity": ("jacoco-check-auth", "pitest-maven", "AuthenticateProviderUseCase"),
        "privacy": ("jacoco-check-deletion", "jacoco.branch.security.minimum"),
    }
    for module, needles in module_checks.items():
        pom = MINDUEL_ROOT / "backend" / module / "pom.xml"
        if not pom.is_file():
            errors.append(f"missing module pom {module}")
            continue
        body = pom.read_text(encoding="utf-8")
        for n in needles:
            if n not in body:
                errors.append(f"{module}/pom.xml missing {n}")
    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.parse_args(argv)

    errors: list[str] = []
    for path, validator in (
        (JACOCO_FILE, validate_jacoco),
        (ANDROID_FILE, validate_android),
        (PIT_FILE, validate_pit),
    ):
        if not path.is_file():
            errors.append(f"missing config {path}")
            continue
        errors.extend(validator(_load(path)))
    errors.extend(validate_parent_pom())

    if errors:
        print("FAIL: coverage/mutation config validation")
        for e in errors:
            print(f"  - {e}")
        return 1
    print("OK: jacoco, android coverage and PIT configs match KB §31.2")
    return 0


if __name__ == "__main__":
    sys.exit(main())
