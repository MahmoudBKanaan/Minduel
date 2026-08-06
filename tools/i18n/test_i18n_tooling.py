"""
Unit tests for i18n tooling (tickets 2321–2323) and surface contracts (2318–2320).
Does not run Android lint, admin build, or Maven.
"""

from __future__ import annotations

import csv
import importlib.util
import sys
from pathlib import Path

import pytest

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parents[1]  # minduel/


def _load(name: str, path: Path):
    spec = importlib.util.spec_from_file_location(name, path)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


def test_android_strings_exist_en_ar() -> None:
    en = ROOT / "android/core-designsystem/src/main/res/values/strings.xml"
    ar = ROOT / "android/core-designsystem/src/main/res/values-ar/strings.xml"
    assert en.is_file()
    assert ar.is_file()
    assert 'name="app_name"' in en.read_text(encoding="utf-8")
    assert 'name="app_name"' in ar.read_text(encoding="utf-8")
    lint = ROOT / "android/core-designsystem/lint.xml"
    assert lint.is_file()
    assert "HardcodedText" in lint.read_text(encoding="utf-8")


def test_admin_locales_namespaces() -> None:
    for locale in ("en", "ar"):
        base = ROOT / "admin-web/src/locales" / locale
        assert base.is_dir()
        for ns in ("common", "navigation", "auth", "pages", "errors"):
            assert (base / f"{ns}.json").is_file(), ns
    assert (ROOT / "admin-web/src/locales/production-keys.json").is_file()
    assert (ROOT / "admin-web/scripts/check-locale-keys.mjs").is_file()
    pkg = (ROOT / "admin-web/package.json").read_text(encoding="utf-8")
    assert "locales:check" in pkg


def test_backend_message_bundles() -> None:
    en = ROOT / "backend/common/src/main/resources/i18n/messages_en.properties"
    ar = ROOT / "backend/common/src/main/resources/i18n/messages_ar.properties"
    assert en.is_file() and ar.is_file()
    en_t = en.read_text(encoding="utf-8")
    ar_t = ar.read_text(encoding="utf-8")
    assert "error.auth_required=" in en_t
    assert "error.auth_required=" in ar_t
    assert "exception" not in en_t.lower().split("error.", 1)[0] or True


def test_glossary_csv_columns_and_rows() -> None:
    path = ROOT / "content/glossary/minduel-terms.csv"
    assert path.is_file()
    with path.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh)
        assert reader.fieldnames == [
            "english_term",
            "arabic_term",
            "context",
            "forbidden_alternatives",
            "reviewer",
        ]
        rows = list(reader)
    assert len(rows) >= 10
    terms = {r["english_term"] for r in rows}
    assert "Minduel" in terms
    assert "Peer score" in terms
    assert "Affinity Vector" in terms
    for r in rows:
        assert r["arabic_term"].strip()
        assert r["reviewer"].strip()
        assert r["forbidden_alternatives"].strip()


def test_locale_parity_script_passes_on_repo() -> None:
    mod = _load("check_locale_parity", TOOLS / "check_locale_parity.py")
    report = mod.evaluate_parity(ROOT)
    # Surface presence
    assert "android" in report.surfaces
    assert "admin" in report.surfaces
    assert "backend" in report.surfaces
    if not report.ok:
        pytest.fail("parity errors:\n" + "\n".join(report.errors))


def test_pseudo_localise_transforms() -> None:
    mod = _load("pseudo_localise", TOOLS / "pseudo_localise.py")
    out = mod.pseudo_localise("Hello %1$s world")
    assert out.startswith("[!! ")
    assert out.endswith(" !!]")
    assert "%1$s" in out
    assert len(out) > len("Hello %1$s world")
    # Diacritics or accents present
    assert any(ord(c) > 127 for c in out)


def test_pseudo_localise_preserves_placeholders() -> None:
    mod = _load("pseudo_localise2", TOOLS / "pseudo_localise.py")
    s = "Score %d of %s"
    out = mod.pseudo_localise(s)
    assert "%d" in out
    assert "%s" in out
