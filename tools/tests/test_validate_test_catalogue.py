"""Unit tests for validate_test_catalogue (ticket 2166). Not required to be executed in CI gate here."""

from __future__ import annotations

from pathlib import Path

import yaml

from validate_test_catalogue import (
    build_requirement_index,
    validate,
    validate_catalogue_structure,
    validate_release_scope_coverage,
)

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def test_real_catalogue_structure_ok() -> None:
    catalogue = yaml.safe_load((ROOT / "tests" / "test-catalogue.yaml").read_text(encoding="utf-8"))
    errors = validate_catalogue_structure(catalogue)
    assert errors == [], errors[:10]


def test_release_scope_requires_mapping() -> None:
    catalogue = {
        "kinds": ["unit"],
        "tests": [
            {
                "id": "TST-UNI-SAMPLE-AAAAAAAA",
                "kind": "unit",
                "path": "backend/foo/BarTest.java",
                "executable": True,
                "requirements": ["FR-001"],
            }
        ],
        "manual_evidence": [],
    }
    register = {
        "requirements": [
            {
                "id": "FR-001",
                "release_scope": True,
                "test_ids": [],
                "evidence": [],
            },
            {
                "id": "FR-002",
                "release_scope": True,
                "test_ids": [],
                "evidence": [],
            },
        ]
    }
    errors = validate_release_scope_coverage(register, catalogue)
    assert any("FR-002" in e for e in errors)
    assert not any(e.startswith("FR-001:") for e in errors)


def test_approved_manual_evidence_satisfies_release_scope() -> None:
    catalogue = {
        "kinds": ["unit"],
        "tests": [],
        "manual_evidence": [
            {
                "id": "MANUAL-PENTEST-2026",
                "status": "approved",
                "requirements": ["NFR-028"],
            }
        ],
    }
    register = {
        "requirements": [
            {"id": "NFR-028", "release_scope": True, "test_ids": [], "evidence": []}
        ]
    }
    assert validate_release_scope_coverage(register, catalogue) == []


def test_build_requirement_index_includes_executable_only() -> None:
    catalogue = {
        "tests": [
            {
                "id": "TST-A",
                "executable": True,
                "requirements": ["FR-010"],
            },
            {
                "id": "TST-B",
                "executable": False,
                "manual": True,
                "approved": False,
                "requirements": ["FR-010"],
            },
        ]
    }
    index = build_requirement_index(catalogue)
    assert index["FR-010"] == ["TST-A"]


def test_validate_end_to_end_on_repo_catalogue() -> None:
    errors = validate(
        ROOT / "tests" / "test-catalogue.yaml",
        ROOT / "docs" / "traceability" / "requirements.yaml",
        require_paths_exist=False,
    )
    # May include FR family without test_ids if register incomplete — structure must still be valid.
    # Filter structural failures only for catalogue
    catalogue_errors = [e for e in errors if e.startswith("tests[") or "duplicate test id" in e]
    assert catalogue_errors == []
