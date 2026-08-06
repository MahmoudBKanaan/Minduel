#!/usr/bin/env python3
"""
Localisation key parity across Android, admin-web, and backend (ticket 2322).

Compares required production keys and fails on:
  - missing keys in any required surface
  - unused required keys (listed as required but absent from all sources)
  - EN/AR imbalance within a surface

Usage:
  py -3 tools/i18n/check_locale_parity.py
  py -3 tools/i18n/check_locale_parity.py --root minduel
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Iterable
from xml.etree import ElementTree as ET

# Shared error keys that must exist on admin + backend (and ideally Android if surfaced).
SHARED_ERROR_PREFIX = "error."


@dataclass
class SurfaceKeys:
    name: str
    en: set[str] = field(default_factory=set)
    ar: set[str] = field(default_factory=set)

    @property
    def both(self) -> set[str]:
        return self.en & self.ar


@dataclass
class ParityReport:
    ok: bool
    errors: list[str] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)
    surfaces: dict[str, dict[str, int]] = field(default_factory=dict)


def parse_android_strings(path: Path) -> set[str]:
    if not path.is_file():
        return set()
    # Resource XML may use android namespace; string names are attributes
    text = path.read_text(encoding="utf-8")
    return set(re.findall(r'<string\s+name="([^"]+)"', text))


def parse_properties(path: Path) -> set[str]:
    keys: set[str] = set()
    if not path.is_file():
        return keys
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key = line.split("=", 1)[0].strip()
        if key:
            keys.add(key)
    return keys


def parse_admin_locale_dir(locale_dir: Path) -> set[str]:
    keys: set[str] = set()
    if not locale_dir.is_dir():
        return keys
    for path in sorted(locale_dir.glob("*.json")):
        if path.name == "production-keys.json":
            continue
        data = json.loads(path.read_text(encoding="utf-8"))
        if isinstance(data, dict):
            keys.update(str(k) for k in data.keys())
    return keys


def load_required_keys(root: Path) -> set[str]:
    required: set[str] = set()
    prod = root / "admin-web" / "src" / "locales" / "production-keys.json"
    if prod.is_file():
        data = json.loads(prod.read_text(encoding="utf-8"))
        required.update(data.get("required_keys") or [])
    # Error codes from backend properties as required shared set
    en_props = root / "backend" / "common" / "src" / "main" / "resources" / "i18n" / "messages_en.properties"
    required.update(k for k in parse_properties(en_props) if k.startswith(SHARED_ERROR_PREFIX))
    return required


def collect_surfaces(root: Path) -> dict[str, SurfaceKeys]:
    android_en = root / "android" / "core-designsystem" / "src" / "main" / "res" / "values" / "strings.xml"
    android_ar = root / "android" / "core-designsystem" / "src" / "main" / "res" / "values-ar" / "strings.xml"
    admin_en = root / "admin-web" / "src" / "locales" / "en"
    admin_ar = root / "admin-web" / "src" / "locales" / "ar"
    backend_en = root / "backend" / "common" / "src" / "main" / "resources" / "i18n" / "messages_en.properties"
    backend_ar = root / "backend" / "common" / "src" / "main" / "resources" / "i18n" / "messages_ar.properties"

    return {
        "android": SurfaceKeys(
            "android",
            parse_android_strings(android_en),
            parse_android_strings(android_ar),
        ),
        "admin": SurfaceKeys(
            "admin",
            parse_admin_locale_dir(admin_en),
            parse_admin_locale_dir(admin_ar),
        ),
        "backend": SurfaceKeys(
            "backend",
            parse_properties(backend_en),
            parse_properties(backend_ar),
        ),
    }


def evaluate_parity(root: Path) -> ParityReport:
    surfaces = collect_surfaces(root)
    required = load_required_keys(root)
    report = ParityReport(ok=True)

    for name, surface in surfaces.items():
        report.surfaces[name] = {
            "en": len(surface.en),
            "ar": len(surface.ar),
            "shared": len(surface.both),
        }
        # Some controlled content keys carry an explicit language segment
        # (for example ``reason.en.harassment`` / ``reason.ar.harassment``).
        # Compare their semantic key while retaining the original keys for
        # required-key checks below.
        normalize = lambda key: key.replace(".en.", ".LOC.").replace(".ar.", ".LOC.")
        en_normalized = {normalize(key) for key in surface.en}
        ar_keys = surface.ar
        if name == "admin":
            ar_keys = ar_keys - {"_meta.arabicCopyNote", "_meta.arabicCopyStatus"}
        ar_normalized = {normalize(key) for key in ar_keys}
        missing_ar = en_normalized - ar_normalized
        missing_en = ar_normalized - en_normalized
        for k in sorted(missing_ar):
            report.errors.append(f"{name}: key in EN missing AR: {k}")
        for k in sorted(missing_en):
            report.errors.append(f"{name}: key in AR missing EN: {k}")

    # Shared error keys: must exist on admin + backend
    admin = surfaces["admin"]
    backend = surfaces["backend"]
    shared_errors = {k for k in required if k.startswith(SHARED_ERROR_PREFIX)}
    for key in sorted(shared_errors):
        if key not in admin.both:
            report.errors.append(f"admin missing required error key (en+ar): {key}")
        if key not in backend.both:
            report.errors.append(f"backend missing required error key (en+ar): {key}")

    # Required non-error production keys must exist on admin
    for key in sorted(required):
        if key.startswith(SHARED_ERROR_PREFIX):
            continue
        if key not in admin.both:
            report.errors.append(f"admin missing required production key (en+ar): {key}")

    # Unused required keys: required but present nowhere
    all_keys = set()
    for s in surfaces.values():
        all_keys |= s.en | s.ar
    unused = required - all_keys
    for key in sorted(unused):
        report.errors.append(f"required key unused / missing from all surfaces: {key}")

    # Android is not required to host API error.* keys; warn if empty
    if not surfaces["android"].en:
        report.errors.append("android: no English string resources found")

    report.ok = len(report.errors) == 0
    return report


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root",
        type=Path,
        default=None,
        help="Minduel monorepo root (default: parent of tools/)",
    )
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args(argv)
    root = args.root
    if root is None:
        root = Path(__file__).resolve().parents[2]
    report = evaluate_parity(root)
    if args.json:
        print(json.dumps(asdict(report), indent=2))
    else:
        print(f"Locale parity (ticket 2322) root={root}")
        for name, stats in report.surfaces.items():
            print(f"  {name}: en={stats['en']} ar={stats['ar']} shared={stats['shared']}")
        for w in report.warnings:
            print(f"WARN: {w}")
        for e in report.errors:
            print(f"ERROR: {e}")
        print("PASS" if report.ok else "FAIL")
    return 0 if report.ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
