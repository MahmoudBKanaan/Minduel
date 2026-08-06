"""Unit tests for bilingual E2E journey planner (ticket 2224)."""

from __future__ import annotations

import importlib.util
import json
from pathlib import Path

import pytest

MOD = Path(__file__).resolve().parent / "run_all_e2e_journeys.py"


def _load():
    spec = importlib.util.spec_from_file_location("run_all_e2e_journeys", MOD)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def mod():
    return _load()


def test_matrix_includes_en_and_ar(mod):
    matrix = mod.plan_matrix()
    langs = {row.get("language") for row in matrix if row.get("language")}
    assert "en" in langs
    assert "ar" in langs
    scenarios = {row["scenario"] for row in matrix if row.get("scenario")}
    assert "first-run-en" in scenarios
    assert "first-run-ar" in scenarios
    assert "maintenance-update" in scenarios
    assert "moderation-appeal" in scenarios


def test_first_run_en_not_duplicated_as_ar_overlay(mod):
    matrix = mod.plan_matrix()
    en_overlays = [
        r
        for r in matrix
        if r.get("scenario") == "first-run-en" and r.get("mode") == "locale_overlay"
    ]
    assert en_overlays == []


def test_plan_all_journeys(mod, tmp_path: Path):
    report = mod.run_all(execute=False, evidence_root=tmp_path / "ev")
    assert report["ticket"] == "2224"
    assert report["mode"] == "plan"
    assert report["languages"] == ["en", "ar"]
    assert len(report["matrix"]) >= 2
    assert report["release_ok"] is True
    assert report["errors"] == []


def test_cli_plan(mod, tmp_path: Path):
    out = tmp_path / "all.json"
    code = mod.main(["--out", str(out), "--evidence-dir", str(tmp_path / "e")])
    assert code == 0
    data = json.loads(out.read_text(encoding="utf-8"))
    assert data["ticket"] == "2224"
    assert data["release_ok"] is True
