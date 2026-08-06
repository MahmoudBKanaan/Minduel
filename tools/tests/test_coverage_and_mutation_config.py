"""Unit tests for coverage/mutation config validators (tickets 2172–2174)."""

from __future__ import annotations

import importlib.util
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
MOD_PATH = Path(__file__).resolve().parent / "validate_coverage_and_mutation_config.py"


def _load_mod():
    spec = importlib.util.spec_from_file_location("validate_coverage_and_mutation_config", MOD_PATH)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def mod():
    return _load_mod()


def test_jacoco_yaml_matches_kb_thresholds(mod):
    data = mod._load(mod.JACOCO_FILE)
    assert mod.validate_jacoco(data) == []


def test_android_yaml_and_script(mod):
    data = mod._load(mod.ANDROID_FILE)
    assert mod.validate_android(data) == []


def test_pit_yaml_covers_required_domains(mod):
    data = mod._load(mod.PIT_FILE)
    assert mod.validate_pit(data) == []
    assert int(data["mutation_threshold_percent"]) >= 75


def test_parent_and_module_poms_wire_gates(mod):
    assert mod.validate_parent_pom() == []


def test_main_ok(mod):
    assert mod.main([]) == 0
