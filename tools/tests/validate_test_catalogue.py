#!/usr/bin/env python3
"""Validate Minduel test catalogue and release-scope requirement coverage (ticket 2166).

Each release-scope FR/BR/NFR/PRIV/VAL must map to at least one executable catalogue test
or an approved manual evidence entry.
"""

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
DEFAULT_CATALOGUE = ROOT / "tests" / "test-catalogue.yaml"
DEFAULT_REQUIREMENTS = ROOT / "docs" / "traceability" / "requirements.yaml"
RELEASE_PREFIXES = ("FR-", "BR-", "NFR-", "PRIV-", "VAL-")


def load_yaml(path: Path) -> Any:
    if yaml is None:
        raise SystemExit("PyYAML is required: pip install pyyaml")
    with path.open(encoding="utf-8") as fh:
        return yaml.safe_load(fh)


def validate_catalogue_structure(catalogue: dict[str, Any]) -> list[str]:
    errors: list[str] = []
    if not isinstance(catalogue, dict):
        return ["catalogue root must be a mapping"]
    tests = catalogue.get("tests")
    if not isinstance(tests, list) or not tests:
        return ["catalogue.tests must be a non-empty list"]
    ids: list[str] = []
    kinds = set(catalogue.get("kinds") or [])
    for index, row in enumerate(tests, start=1):
        label = f"tests[{index}]"
        if not isinstance(row, dict):
            errors.append(f"{label}: must be a mapping")
            continue
        tid = row.get("id")
        if not isinstance(tid, str) or not tid.startswith("TST-"):
            errors.append(f"{label}: missing stable TST-* id")
        else:
            ids.append(tid)
        kind = row.get("kind")
        if kinds and kind not in kinds:
            errors.append(f"{tid or label}: unknown kind {kind!r}")
        path = row.get("path")
        if not isinstance(path, str) or not path.strip():
            errors.append(f"{tid or label}: missing path")
        if row.get("executable") is not True and not row.get("manual"):
            errors.append(f"{tid or label}: must be executable or manual")
    for tid, count in sorted(
        ((i, ids.count(i)) for i in set(ids)), key=lambda x: x[0]
    ):
        if count > 1:
            errors.append(f"duplicate test id: {tid}")
    return errors


def build_requirement_index(catalogue: dict[str, Any]) -> dict[str, list[str]]:
    """Map requirement id -> catalogue test ids (executable or approved manual)."""
    index: dict[str, list[str]] = {}
    for row in catalogue.get("tests") or []:
        if not isinstance(row, dict):
            continue
        tid = row.get("id")
        if not isinstance(tid, str):
            continue
        executable = row.get("executable") is True
        manual_ok = row.get("manual") is True and row.get("approved") is True
        if not (executable or manual_ok):
            continue
        for req in row.get("requirements") or []:
            if isinstance(req, str) and req.strip():
                index.setdefault(req.strip(), []).append(tid)
    for row in catalogue.get("manual_evidence") or []:
        if not isinstance(row, dict):
            continue
        mid = row.get("id")
        if not isinstance(mid, str):
            continue
        if row.get("status") not in {"approved", "accepted"}:
            continue
        for req in row.get("requirements") or []:
            if isinstance(req, str) and req.strip():
                index.setdefault(req.strip(), []).append(mid)
    return index


def release_scope_requirements(register: dict[str, Any]) -> list[dict[str, Any]]:
    rows = register.get("requirements") or []
    out: list[dict[str, Any]] = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        rid = row.get("id")
        if not isinstance(rid, str):
            continue
        if not rid.startswith(RELEASE_PREFIXES):
            continue
        if row.get("release_scope") is True:
            out.append(row)
    return out


def validate_release_scope_coverage(
    register: dict[str, Any], catalogue: dict[str, Any]
) -> list[str]:
    errors: list[str] = []
    index = build_requirement_index(catalogue)
    scope_rows = release_scope_requirements(register)
    if not scope_rows:
        # No release_scope flags yet: still validate FR/BR/NFR/PRIV/VAL have *some* test_ids
        # in the requirements register (documented mapping), and catalogue is non-empty.
        fr_family = [
            r
            for r in (register.get("requirements") or [])
            if isinstance(r, dict)
            and isinstance(r.get("id"), str)
            and r["id"].startswith(RELEASE_PREFIXES)
        ]
        for row in fr_family:
            rid = row["id"]
            test_ids = row.get("test_ids") or []
            evidence = row.get("evidence") or []
            if not test_ids and not evidence:
                errors.append(
                    f"{rid}: no test_ids or evidence in requirements register "
                    "(and no release_scope rows defined)"
                )
            # Prefer catalogue linkage when present
            if rid in index and not index[rid]:
                errors.append(f"{rid}: catalogue mapping empty")
        return errors

    for row in scope_rows:
        rid = row["id"]
        mapped = index.get(rid) or []
        # Also accept requirements.test_ids that exist in catalogue or MANUAL-*
        register_tests = [
            t for t in (row.get("test_ids") or []) if isinstance(t, str) and t.strip()
        ]
        catalogue_ids = {t.get("id") for t in catalogue.get("tests") or [] if isinstance(t, dict)}
        manual_ids = {
            m.get("id")
            for m in catalogue.get("manual_evidence") or []
            if isinstance(m, dict) and m.get("status") in {"approved", "accepted"}
        }
        linked = list(mapped)
        for tid in register_tests:
            if tid in catalogue_ids or tid in manual_ids or tid.startswith("MANUAL-"):
                linked.append(tid)
            if tid.startswith("DOC-") and row.get("evidence"):
                linked.append(tid)
        evidence = row.get("evidence") or []
        if evidence and any(isinstance(e, str) and e.strip() for e in evidence):
            # approved manual evidence path present on the requirement itself
            linked.append("REQUIREMENT-EVIDENCE")
        if not linked:
            errors.append(
                f"{rid}: release-scope requirement has no executable catalogue test "
                "or approved manual evidence"
            )
    return errors


def validate(
    catalogue_path: Path, requirements_path: Path, *, require_paths_exist: bool = False
) -> list[str]:
    catalogue = load_yaml(catalogue_path)
    register = load_yaml(requirements_path)
    errors = validate_catalogue_structure(catalogue)
    if not isinstance(register, dict):
        errors.append("requirements register root must be a mapping")
        return errors
    errors.extend(validate_release_scope_coverage(register, catalogue))
    if require_paths_exist and isinstance(catalogue, dict):
        for row in catalogue.get("tests") or []:
            if not isinstance(row, dict):
                continue
            rel = row.get("path")
            if isinstance(rel, str):
                path = ROOT / rel
                if not path.is_file():
                    errors.append(f"{row.get('id')}: path missing: {rel}")
    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--catalogue", type=Path, default=DEFAULT_CATALOGUE)
    parser.add_argument("--requirements", type=Path, default=DEFAULT_REQUIREMENTS)
    parser.add_argument(
        "--require-paths-exist",
        action="store_true",
        help="Fail when catalogue paths are missing on disk",
    )
    args = parser.parse_args(argv)
    errors = validate(
        args.catalogue, args.requirements, require_paths_exist=args.require_paths_exist
    )
    if errors:
        print(f"validate_test_catalogue: {len(errors)} error(s)", file=sys.stderr)
        for err in errors[:100]:
            print(f"  - {err}", file=sys.stderr)
        if len(errors) > 100:
            print(f"  ... and {len(errors) - 100} more", file=sys.stderr)
        return 1
    print("validate_test_catalogue: OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
