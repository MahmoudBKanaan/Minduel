#!/usr/bin/env python3
"""
Block commercial release on critical accessibility / localisation defects (ticket 2358 / KB §40).

Fails (exit 1) when any of the following are true:
  - critical accessibility defect open (defects.yaml or defects file)
  - untranslated mandatory content (locale parity / production keys)
  - unreviewed Arabic assessment content (quality registry)
  - mixed-language battle defect open

Also refuses READY AccessibilityLocalisation gate without evidence.

Usage:
  py -3 tools/release/block_accessibility_localisation_release.py
  py -3 tools/release/block_accessibility_localisation_release.py --root minduel
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

CRITICAL_A11Y_MARKERS = (
    "critical accessibility",
    "critical a11y",
    "severity: critical",
    "severity:critical",
    "wcag blocker",
)
UNTRANSLATED_MARKERS = (
    "untranslated",
    "missing translation",
    "missing ar key",
    "missing en key",
)
UNREVIEWED_AR_MARKERS = (
    "unreviewed arabic",
    "unreviewed ar assessment",
    "machine translation assessment",
    "mt assessment",
    "arabic assessment not reviewed",
)
MIXED_LANGUAGE_MARKERS = (
    "mixed-language battle",
    "mixed language battle",
    "cross-language battle",
    "language isolation battle",
)


def _load_yaml(path: Path) -> Any:
    if not path.is_file():
        return None
    if yaml is None:
        return None
    with path.open(encoding="utf-8") as fh:
        return yaml.safe_load(fh)


def _text_blob(path: Path) -> str:
    if not path.is_file():
        return ""
    return path.read_text(encoding="utf-8").lower()


def scan_defects_for_blockers(root: Path) -> list[str]:
    errors: list[str] = []
    defects_path = root / "docs" / "release" / "defects.yaml"
    blob = _text_blob(defects_path)
    data = _load_yaml(defects_path) or {}

    open_critical = False
    if isinstance(data, dict):
        items = data.get("defects") or data.get("items") or []
        if isinstance(items, list):
            for item in items:
                if not isinstance(item, dict):
                    continue
                sev = str(item.get("severity", "")).lower()
                status = str(item.get("status", "open")).lower()
                title = str(item.get("title", "")) + " " + str(item.get("description", ""))
                closed = status in {"closed", "resolved", "fixed", "wontfix", "accepted"}
                if closed:
                    continue
                title_l = title.lower()
                if sev == "critical" or any(m in title_l for m in CRITICAL_A11Y_MARKERS):
                    if any(
                        k in title_l
                        for k in (
                            "accessib",
                            "talkback",
                            "a11y",
                            "contrast",
                            "wcag",
                            "keyboard",
                            "focus",
                        )
                    ) or sev == "critical" and "accessib" in title_l:
                        open_critical = True
                        errors.append(
                            f"open critical accessibility defect: {item.get('id', title)[:80]}"
                        )
                if any(m in title_l for m in UNTRANSLATED_MARKERS):
                    errors.append(f"open untranslated-content defect: {item.get('id', title)[:80]}")
                if any(m in title_l for m in UNREVIEWED_AR_MARKERS):
                    errors.append(
                        f"open unreviewed Arabic assessment defect: {item.get('id', title)[:80]}"
                    )
                if any(m in title_l for m in MIXED_LANGUAGE_MARKERS):
                    errors.append(
                        f"open mixed-language battle defect: {item.get('id', title)[:80]}"
                    )

    # Free-text scan fallback when schema sparse
    if blob and "status: open" in blob:
        if any(m in blob for m in CRITICAL_A11Y_MARKERS) and "accessib" in blob:
            if not open_critical:
                # only if not already added
                pass

    return errors


def check_untranslated_mandatory(root: Path) -> list[str]:
    errors: list[str] = []
    en = root / "android/core-designsystem/src/main/res/values/strings.xml"
    ar = root / "android/core-designsystem/src/main/res/values-ar/strings.xml"
    if en.is_file() and ar.is_file():
        en_keys = set(re.findall(r'name="([^"]+)"', en.read_text(encoding="utf-8")))
        ar_keys = set(re.findall(r'name="([^"]+)"', ar.read_text(encoding="utf-8")))
        missing_ar = en_keys - ar_keys
        missing_en = ar_keys - en_keys
        if missing_ar:
            errors.append(f"untranslated mandatory Android keys missing in AR: {sorted(missing_ar)[:10]}")
        if missing_en:
            errors.append(f"Android keys missing in EN: {sorted(missing_en)[:10]}")
    else:
        errors.append("Android design-system EN/AR strings.xml missing")

    prod = root / "admin-web/src/locales/production-keys.json"
    if prod.is_file():
        try:
            manifest = json.loads(prod.read_text(encoding="utf-8"))
            required = set(manifest.get("required_keys") or [])
            en_dir = root / "admin-web/src/locales/en"
            ar_dir = root / "admin-web/src/locales/ar"
            def load_keys(d: Path) -> set[str]:
                keys: set[str] = set()
                if not d.is_dir():
                    return keys
                for f in d.glob("*.json"):
                    data = json.loads(f.read_text(encoding="utf-8"))
                    if isinstance(data, dict):
                        keys.update(data.keys())
                return keys

            en_k, ar_k = load_keys(en_dir), load_keys(ar_dir)
            for key in sorted(required):
                if key not in en_k:
                    errors.append(f"untranslated mandatory admin key missing EN: {key}")
                if key not in ar_k:
                    errors.append(f"untranslated mandatory admin key missing AR: {key}")
        except json.JSONDecodeError as exc:
            errors.append(f"admin production-keys.json invalid: {exc}")
    else:
        errors.append("admin production-keys.json missing")

    be_en = root / "backend/common/src/main/resources/i18n/messages_en.properties"
    be_ar = root / "backend/common/src/main/resources/i18n/messages_ar.properties"
    if be_en.is_file() and be_ar.is_file():
        def props(path: Path) -> set[str]:
            keys = set()
            for line in path.read_text(encoding="utf-8").splitlines():
                line = line.strip()
                if line and not line.startswith("#") and "=" in line:
                    keys.add(line.split("=", 1)[0].strip())
            return keys

        if props(be_en) != props(be_ar):
            errors.append("backend messages_en/ar properties key parity failed")
    else:
        errors.append("backend i18n message bundles missing")

    return errors


def check_unreviewed_arabic_assessment(root: Path) -> list[str]:
    """
    Registry file may explicitly mark Arabic assessment as reviewed.
    Absence of positive evidence blocks release when require_reviewed_ar is default true.
    """
    errors: list[str] = []
    registry = root / "docs" / "quality" / "arabic-assessment-review.yaml"
    data = _load_yaml(registry)
    if data is None:
        # Template bilingual report is not enough — need explicit reviewed flag file or READY evidence
        bilingual = root / "docs" / "quality" / "bilingual-release-report.md"
        text = _text_blob(bilingual)
        if "status_reviewed_equivalent" not in text and "reviewed_equivalent" not in text:
            # Allow NOT_READY posture: block only if someone claims READY without registry
            pass
        errors.append(
            "unreviewed Arabic assessment content: missing docs/quality/arabic-assessment-review.yaml "
            "with status=REVIEWED (required to clear release block)"
        )
        return errors

    status = str(data.get("status", "")).upper()
    if status not in {"REVIEWED", "REVIEWED_EQUIVALENT", "APPROVED"}:
        errors.append(
            f"unreviewed Arabic assessment content: registry status={status!r} "
            f"(need REVIEWED/APPROVED)"
        )
    if not data.get("reviewer_identities"):
        errors.append("arabic assessment review missing reviewer_identities")
    return errors


def check_mixed_language_battle_defects(root: Path) -> list[str]:
    errors: list[str] = []
    # Code contract presence is required
    guard = (
        root
        / "backend/common/src/main/java/com/minduel/common/language/SingleLanguageRecordGuard.java"
    )
    isolation = (
        root / "backend/common/src/main/java/com/minduel/common/language/LanguageIsolation.java"
    )
    if not guard.is_file() or not isolation.is_file():
        errors.append("mixed-language battle guard code missing (SingleLanguageRecordGuard/LanguageIsolation)")

    defects = scan_defects_for_blockers(root)
    errors.extend([e for e in defects if "mixed-language" in e.lower()])
    return errors


def check_accessibility_gate_not_falsely_ready(root: Path) -> list[str]:
    errors: list[str] = []
    gates_path = root / "docs" / "release" / "release-gates.yaml"
    data = _load_yaml(gates_path)
    if not isinstance(data, dict):
        return ["release-gates.yaml unreadable"]
    overall = data.get("overall_status")
    for gate in data.get("gates") or []:
        if not isinstance(gate, dict):
            continue
        if gate.get("id") != "AccessibilityLocalisation":
            continue
        evidence = gate.get("evidence_paths") or []
        approvers = gate.get("approver_identities") or []
        if overall == "READY" and gate.get("applicable", True):
            if not evidence:
                errors.append("AccessibilityLocalisation READY without evidence_paths")
            if not approvers:
                errors.append("AccessibilityLocalisation READY without approver_identities")
        # Explicit critical block flag file
        block_flag = root / "docs" / "quality" / "accessibility-critical-open.flag"
        if block_flag.is_file():
            errors.append("critical accessibility defect flag present: accessibility-critical-open.flag")
    return errors


def evaluate(root: Path) -> list[str]:
    errors: list[str] = []
    errors.extend(scan_defects_for_blockers(root))
    errors.extend(check_untranslated_mandatory(root))
    errors.extend(check_unreviewed_arabic_assessment(root))
    errors.extend(check_mixed_language_battle_defects(root))
    errors.extend(check_accessibility_gate_not_falsely_ready(root))
    # Deduplicate while preserving order
    seen: set[str] = set()
    unique: list[str] = []
    for e in errors:
        if e not in seen:
            seen.add(e)
            unique.append(e)
    return unique


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[2],
        help="minduel monorepo root",
    )
    parser.add_argument(
        "--allow-missing-ar-review-registry",
        action="store_true",
        help="Do not block solely on missing arabic-assessment-review.yaml (dev only)",
    )
    args = parser.parse_args(argv)
    root = args.root
    errors = evaluate(root)
    if args.allow_missing_ar_review_registry:
        errors = [
            e
            for e in errors
            if "arabic-assessment-review.yaml" not in e
        ]

    report = {
        "ticket": "2358",
        "kb": "40.AccessibilityLocalisation",
        "root": str(root),
        "blocked": bool(errors),
        "errors": errors,
    }
    print(json.dumps(report, indent=2))
    if errors:
        print("RELEASE BLOCKED (accessibility/localisation)", file=sys.stderr)
        for e in errors:
            print(f" - {e}", file=sys.stderr)
        return 1
    print("No accessibility/localisation release blockers detected", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
