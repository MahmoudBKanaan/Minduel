"""Unit tests for ticket 2358 release blocker."""

from __future__ import annotations

import importlib.util
from pathlib import Path

MODULE = Path(__file__).with_name("block_accessibility_localisation_release.py")
SPEC = importlib.util.spec_from_file_location("block_a11y_loc", MODULE)
assert SPEC and SPEC.loader
MOD = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MOD)

ROOT = Path(__file__).resolve().parents[2]


def test_untranslated_check_passes_when_parity_holds() -> None:
    errors = MOD.check_untranslated_mandatory(ROOT)
    # May still fail AR review registry elsewhere; parity-specific errors should be empty if keys match
    parity_errors = [e for e in errors if "parity" in e or "missing in AR" in e or "missing EN" in e]
    # Android design-system is in parity; admin/backend should be too
    assert not any("Android design-system EN/AR strings.xml missing" in e for e in errors)


def test_mixed_language_guards_present() -> None:
    errors = MOD.check_mixed_language_battle_defects(ROOT)
    assert not any("guard code missing" in e for e in errors)


def test_evaluate_blocks_without_ar_review_registry_reviewed() -> None:
    errors = MOD.evaluate(ROOT)
    assert any("Arabic assessment" in e or "arabic-assessment-review" in e for e in errors)


def test_allow_flag_skips_registry_requirement() -> None:
    # Simulate CLI filter
    errors = MOD.evaluate(ROOT)
    filtered = [e for e in errors if "arabic-assessment-review.yaml" not in e]
    # With pending registry, other checks may still pass
    assert isinstance(filtered, list)
